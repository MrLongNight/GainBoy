package io.github.mrlongnight.gainboy.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Media3 adapter with reusable block buffers and frame-aligned input carry-over. */
class CustomDspAudioProcessor : BaseAudioProcessor() {
    private val chain = DspChain()
    private val left = FloatArray(BLOCK_FRAMES)
    private val right = FloatArray(BLOCK_FRAMES)
    private val pendingBytes = ByteArray(MAX_BYTES_PER_FRAME)
    private val pendingFrame = ByteBuffer.allocate(MAX_BYTES_PER_FRAME).order(ByteOrder.nativeOrder())
    private val outputBufferPool = ReusableOutputBufferPool()
    private var pendingCount = 0
    private var channels = 2
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 0
    private var bytesPerFrame = 0
    private var sampleRate = 48000

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val valid = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!valid || inputAudioFormat.channelCount !in 1..2 || inputAudioFormat.sampleRate <= 0) {
            encoding = C.ENCODING_INVALID
            return AudioProcessor.AudioFormat.NOT_SET
        }
        channels = inputAudioFormat.channelCount
        sampleRate = inputAudioFormat.sampleRate
        encoding = inputAudioFormat.encoding
        bytesPerSample = if (encoding == C.ENCODING_PCM_16BIT) 2 else 4
        bytesPerFrame = bytesPerSample * channels
        chain.configure(inputAudioFormat.sampleRate, channels)
        DspEngineBridge.attachChain(chain)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (encoding == C.ENCODING_INVALID || !inputBuffer.hasRemaining()) return
        val oldOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.nativeOrder())
        try {
            var pendingFrameReady = false
            if (pendingCount > 0) {
                while (pendingCount < bytesPerFrame && inputBuffer.hasRemaining()) {
                    pendingBytes[pendingCount++] = inputBuffer.get()
                }
                if (pendingCount < bytesPerFrame) return
                pendingFrameReady = true
            }

            val availableFrames = inputBuffer.remaining() / bytesPerFrame
            val blockCapacity = BLOCK_FRAMES - if (pendingFrameReady) 1 else 0
            val framesToProcess = minOf(availableFrames, blockCapacity)
            val outputFrames = framesToProcess + if (pendingFrameReady) 1 else 0
            if (outputFrames == 0) {
                while (inputBuffer.hasRemaining()) pendingBytes[pendingCount++] = inputBuffer.get()
                return
            }

            // The one-slot lease reuses BaseAudioProcessor's retained direct buffer without callback allocation.
            val output = acquireOutputBuffer(outputFrames * bytesPerFrame)
            if (pendingFrameReady) {
                pendingFrame.clear()
                pendingFrame.put(pendingBytes, 0, bytesPerFrame)
                pendingFrame.flip()
                decodeSingleFrame(pendingFrame)
                chain.processBlock(left, right, 1)
                encodeSingleFrame(output)
                pendingCount = 0
            }

            var remaining = framesToProcess
            while (remaining > 0) {
                val frames = minOf(remaining, BLOCK_FRAMES)
                if (encoding == C.ENCODING_PCM_16BIT) {
                    if (channels == 2) PcmCodec.decodePcm16Stereo(inputBuffer, left, right, frames)
                    else {
                        PcmCodec.decodePcm16(inputBuffer, left, frames)
                        copyMono(frames)
                    }
                } else {
                    if (channels == 2) PcmCodec.decodeFloatStereo(inputBuffer, left, right, frames)
                    else {
                        PcmCodec.decodeFloat(inputBuffer, left, frames)
                        copyMono(frames)
                    }
                }
                chain.processBlock(left, right, frames)
                if (encoding == C.ENCODING_PCM_16BIT) {
                    if (channels == 2) PcmCodec.encodePcm16Stereo(left, right, output, frames)
                    else PcmCodec.encodePcm16(left, output, frames)
                } else {
                    if (channels == 2) PcmCodec.encodeFloatStereo(left, right, output, frames)
                    else PcmCodec.encodeFloat(left, output, frames)
                }
                remaining -= frames
            }

            // Only retain a trailing partial frame after all complete frames in this input were consumed.
            if (framesToProcess == availableFrames) {
                pendingCount = 0
                while (inputBuffer.hasRemaining()) pendingBytes[pendingCount++] = inputBuffer.get()
            }
            output.flip()
        } finally {
            inputBuffer.order(oldOrder)
        }
    }

    /** Flush the limiter's delayed tail so the final lookahead window is not truncated at track end. */
    override fun onQueueEndOfStream() {
        pendingCount = 0 // An incomplete PCM frame is not a playable sample.
        val framesToDrain = chain.lookaheadLatencySamples
        if (encoding == C.ENCODING_INVALID || framesToDrain <= 0) return
        val bytesPerFrame = bytesPerSample * channels
        val output = acquireOutputBuffer(framesToDrain * bytesPerFrame)
        var remaining = framesToDrain
        while (remaining > 0) {
            val frames = minOf(remaining, BLOCK_FRAMES)
            left.fill(0f, 0, frames)
            right.fill(0f, 0, frames)
            chain.processEndOfStreamPadding(left, right, frames)
            if (encoding == C.ENCODING_PCM_16BIT) {
                if (channels == 2) PcmCodec.encodePcm16Stereo(left, right, output, frames)
                else PcmCodec.encodePcm16(left, output, frames)
            } else {
                if (channels == 2) PcmCodec.encodeFloatStereo(left, right, output, frames)
                else PcmCodec.encodeFloat(left, output, frames)
            }
            remaining -= frames
        }
        output.flip()
    }

    override fun onFlush() {
        pendingCount = 0
        chain.reset()
        chain.setMeteringActive(DspEngineBridge.isMeteringActive())
        preallocateOutputBuffer()
    }

    /**
     * Allocate Media3's reusable output buffer before audio starts. BaseAudioProcessor retains
     * the capacity after getOutput(), so queueInput() and the limiter's EOS drain reuse it.
     */
    private fun preallocateOutputBuffer() {
        if (bytesPerFrame <= 0) return
        val maxDrainFrames = channelsSampleRateForDrain()
        val capacityFrames = maxOf(BLOCK_FRAMES, maxDrainFrames)
        val buffer = replaceOutputBuffer(capacityFrames * bytesPerFrame)
        outputBufferPool.retain(buffer)
        buffer.position(buffer.limit())
        super.getOutput() // Return the empty buffer while retaining BaseAudioProcessor's allocation.
    }

    /** Re-select the retained BaseAudioProcessor buffer and validate the preallocated lease. */
    private fun acquireOutputBuffer(requiredBytes: Int): ByteBuffer {
        val buffer = replaceOutputBuffer(requiredBytes)
        outputBufferPool.requireLease(buffer, requiredBytes)
        return buffer.order(ByteOrder.nativeOrder())
    }

    private fun channelsSampleRateForDrain(): Int = (sampleRate / 100).coerceAtLeast(1)

    override fun onReset() {
        pendingCount = 0
        outputBufferPool.clear()
        chain.reset()
        DspEngineBridge.detachChain(chain)
        encoding = C.ENCODING_INVALID
        bytesPerSample = 0
        bytesPerFrame = 0
    }

    private fun decodeSingleFrame(frame: ByteBuffer) {
        if (encoding == C.ENCODING_PCM_16BIT) {
            left[0] = frame.short / 32768f
            if (channels == 2) right[0] = frame.short / 32768f else right[0] = left[0]
        } else {
            left[0] = finite(frame.float)
            if (channels == 2) right[0] = finite(frame.float) else right[0] = left[0]
        }
    }

    private fun encodeSingleFrame(output: ByteBuffer) {
        if (encoding == C.ENCODING_PCM_16BIT) {
            if (channels == 2) PcmCodec.encodePcm16Stereo(left, right, output, 1)
            else PcmCodec.encodePcm16(left, output, 1)
        } else {
            if (channels == 2) PcmCodec.encodeFloatStereo(left, right, output, 1)
            else PcmCodec.encodeFloat(left, output, 1)
        }
    }

    private fun copyMono(frameCount: Int) {
        var i = 0
        while (i < frameCount) {
            right[i] = left[i]
            i++
        }
    }

    private fun finite(value: Float) = if (value.isFinite()) value else 0f

    /**
     * BaseAudioProcessor exposes only one outstanding output buffer. This pool deliberately has
     * one slot: its direct ByteBuffer is retained by BaseAudioProcessor between getOutput() calls.
     * All capacity growth happens in onFlush(), never in queueInput() or EOS draining.
     */
    private class ReusableOutputBufferPool {
        private var retainedBuffer: ByteBuffer? = null
        private var retainedCapacityBytes = 0

        fun retain(buffer: ByteBuffer) {
            check(buffer.isDirect) { "Media3 output storage must be direct" }
            retainedBuffer = buffer
            retainedCapacityBytes = buffer.capacity()
        }

        fun requireLease(candidate: ByteBuffer, requiredBytes: Int) {
            check(candidate === retainedBuffer) { "Media3 replaced the preallocated output buffer" }
            check(requiredBytes in 0..retainedCapacityBytes) {
                "Output request $requiredBytes exceeds the preallocated pool capacity $retainedCapacityBytes"
            }
        }

        fun clear() {
            retainedBuffer = null
            retainedCapacityBytes = 0
        }
    }

    private companion object {
        const val BLOCK_FRAMES = 1024
        const val MAX_BYTES_PER_FRAME = 8
    }
}

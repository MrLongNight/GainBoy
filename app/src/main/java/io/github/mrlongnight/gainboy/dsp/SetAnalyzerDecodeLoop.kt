package io.github.mrlongnight.gainboy.dsp

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Drains every immediately available codec buffer without blocking. When neither side moves,
 * one bounded wait alternates between input and output so a full input queue cannot starve output.
 */
internal object SetAnalyzerDecodeLoop {
    suspend fun decodeRawStream(
        extractor: MediaExtractor,
        buffer: ByteBuffer,
        encoding: Int,
        accumulator: LoudnessAccumulator,
        progress: SetAnalysisProgress,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ) {
        val pcmAccumulator = SetAnalyzerPcmAccumulator()
        while (true) {
            currentCoroutineContext().ensureActive()
            val sampleTimeUs = extractor.sampleTime
            if (sampleTimeUs < 0L) break
            buffer.clear()
            val size = diagnostics.measureExtractorRead { extractor.readSampleData(buffer, 0) }
            if (size <= 0) break
            buffer.position(0)
            buffer.limit(size)
            diagnostics.measureAccumulation {
                pcmAccumulator.accumulate(buffer, encoding, accumulator)
            }
            diagnostics.recordPcmProfile(accumulator.pcmProfileSnapshot())
            diagnostics.recordSamplesAnalyzed(accumulator.samplesAnalyzed)
            progress.update(sampleTimeUs)
            diagnostics.measureExtractorRead { extractor.advance() }
        }
    }

    suspend fun decodeCodecStream(
        extractor: MediaExtractor,
        codec: MediaCodec,
        pcmConfig: IntArray,
        accumulator: LoudnessAccumulator,
        progress: SetAnalysisProgress,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ) {
        val info = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false
        var waitForInputNext = true
        var lastProgressAtMs = SystemClock.elapsedRealtime()
        val pcmAccumulator = SetAnalyzerPcmAccumulator()

        while (!outputEnded) {
            currentCoroutineContext().ensureActive()
            var madeProgress = false

            if (!inputEnded) {
                while (!inputEnded) {
                    currentCoroutineContext().ensureActive()
                    val inputIndex = diagnostics.measureInputWait {
                        codec.dequeueInputBuffer(0L)
                    }
                    if (inputIndex < 0) break
                    inputEnded = queueNextInput(
                        extractor, codec, inputIndex, progress, diagnostics
                    )
                    madeProgress = true
                }
            }

            while (!outputEnded) {
                currentCoroutineContext().ensureActive()
                val outputIndex = diagnostics.measureOutputWait {
                    codec.dequeueOutputBuffer(info, 0L)
                }
                when {
                    outputIndex >= 0 -> {
                        outputEnded = consumeOutput(
                            codec, outputIndex, info, pcmConfig, accumulator, pcmAccumulator, diagnostics
                        )
                        madeProgress = true
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        updateOutputFormat(codec, pcmConfig, diagnostics)
                        madeProgress = true
                    }
                    else -> break
                }
            }

            if (madeProgress) {
                lastProgressAtMs = SystemClock.elapsedRealtime()
                continue
            }

            val blockForInput = !inputEnded && waitForInputNext
            waitForInputNext = !waitForInputNext
            if (blockForInput) {
                val inputIndex = diagnostics.measureInputWait {
                    codec.dequeueInputBuffer(DEQUEUE_WAIT_TIMEOUT_US)
                }
                if (inputIndex >= 0) {
                    inputEnded = queueNextInput(
                        extractor, codec, inputIndex, progress, diagnostics
                    )
                    madeProgress = true
                } else {
                    diagnostics.recordTimeout()
                }
            } else {
                val outputIndex = diagnostics.measureOutputWait {
                    codec.dequeueOutputBuffer(info, DEQUEUE_WAIT_TIMEOUT_US)
                }
                when {
                    outputIndex >= 0 -> {
                        outputEnded = consumeOutput(
                            codec, outputIndex, info, pcmConfig, accumulator, pcmAccumulator, diagnostics
                        )
                        madeProgress = true
                    }
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        updateOutputFormat(codec, pcmConfig, diagnostics)
                        madeProgress = true
                    }
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> diagnostics.recordTimeout()
                }
            }

            if (madeProgress) {
                lastProgressAtMs = SystemClock.elapsedRealtime()
            } else if (SystemClock.elapsedRealtime() - lastProgressAtMs > IDLE_TIMEOUT_MS) {
                throw UnsupportedAudioFormatException("Audio-Decoder liefert länger als 5 Sekunden keine Daten")
            }
        }
    }

    private fun queueNextInput(
        extractor: MediaExtractor,
        codec: MediaCodec,
        inputIndex: Int,
        progress: SetAnalysisProgress,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ): Boolean {
        val input = codec.getInputBuffer(inputIndex)
            ?: throw UnsupportedAudioFormatException("Decoder-Inputbuffer nicht verfügbar")
        input.clear()
        val sampleTimeUs = extractor.sampleTime
        if (sampleTimeUs < 0L) {
            codec.queueInputBuffer(
                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
            )
            return true
        }

        val size = diagnostics.measureExtractorRead {
            extractor.readSampleData(input, 0)
        }
        if (size < 0) {
            codec.queueInputBuffer(
                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
            )
            return true
        }
        codec.queueInputBuffer(inputIndex, 0, size, sampleTimeUs, 0)
        progress.update(sampleTimeUs)
        diagnostics.measureExtractorRead { extractor.advance() }
        return false
    }

    private fun consumeOutput(
        codec: MediaCodec,
        outputIndex: Int,
        info: MediaCodec.BufferInfo,
        pcmConfig: IntArray,
        accumulator: LoudnessAccumulator,
        pcmAccumulator: SetAnalyzerPcmAccumulator,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ): Boolean {
        val output = codec.getOutputBuffer(outputIndex)
        try {
            val codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (output != null && info.size > 0 && !codecConfig) {
                output.position(info.offset)
                output.limit(info.offset + info.size)
                diagnostics.measureAccumulation {
                    pcmAccumulator.accumulate(output, pcmConfig[0], accumulator)
                }
                diagnostics.recordPcmProfile(accumulator.pcmProfileSnapshot())
                diagnostics.recordSamplesAnalyzed(accumulator.samplesAnalyzed)
            }
        } finally {
            codec.releaseOutputBuffer(outputIndex, false)
        }
        return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
    }

    private fun updateOutputFormat(
        codec: MediaCodec,
        pcmConfig: IntArray,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ) {
        val format = codec.outputFormat
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            pcmConfig[0] = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            diagnostics.setPcmEncoding(pcmConfig[0])
        }
        if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            val outputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            if (outputChannels != pcmConfig[1]) {
                throw UnsupportedAudioFormatException("Decoder hat die Kanalzahl geändert")
            }
        }
        if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            val outputSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (outputSampleRate != pcmConfig[2]) {
                throw UnsupportedAudioFormatException("Decoder hat die Samplerate geändert")
            }
        }
    }

    private const val DEQUEUE_WAIT_TIMEOUT_US = 10_000L
    private const val IDLE_TIMEOUT_MS = 5_000L
}

package io.github.mrlongnight.gainboy.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import io.github.mrlongnight.gainboy.dsp.model.AutoLevelSettings
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.stages.AutoLevelStage
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CustomDspAudioProcessorTest {
    @Test fun pcm16RoundTripsExtremesAndZero() {
        val input = ByteBuffer.allocate(6).order(ByteOrder.nativeOrder())
        input.putShort(Short.MIN_VALUE).putShort(0).putShort(Short.MAX_VALUE)
        input.flip()
        val decoded = FloatArray(3)
        PcmCodec.decodePcm16(input, decoded, 3)
        assertEquals(-1f, decoded[0], 0f)
        assertEquals(0f, decoded[1], 0f)
        assertTrue(decoded[2] > 0.999f)
        val encoded = ByteBuffer.allocate(6).order(ByteOrder.nativeOrder())
        PcmCodec.encodePcm16(decoded, encoded, 3)
        encoded.flip()
        assertEquals(Short.MIN_VALUE, encoded.short)
        assertEquals(0, encoded.short.toInt())
        assertEquals(Short.MAX_VALUE, encoded.short)
    }

    @Test fun oddPcm16BufferProcessesOnlyCompleteSamples() {
        val input = ByteBuffer.allocate(5).order(ByteOrder.nativeOrder())
        input.putShort(1000).putShort(-1000).put(0x55)
        input.flip()
        val completeSamples = input.remaining() / 2
        val decoded = FloatArray(completeSamples)
        PcmCodec.decodePcm16(input, decoded, completeSamples)
        assertEquals(2, completeSamples)
        assertEquals(1000f / 32768f, decoded[0], 0f)
        assertEquals(-1000f / 32768f, decoded[1], 0f)
        assertEquals(1, input.remaining())
    }

    @Test fun stereoSamplesStayInterleaved() {
        val input = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder())
        input.putShort(1000).putShort(-2000).putShort(3000).putShort(-4000)
        input.flip()
        val left = FloatArray(2)
        val right = FloatArray(2)
        PcmCodec.decodePcm16Stereo(input, left, right, 2)
        assertEquals(1000f / 32768f, left[0], 0f)
        assertEquals(-2000f / 32768f, right[0], 0f)
        assertEquals(3000f / 32768f, left[1], 0f)
        assertEquals(-4000f / 32768f, right[1], 0f)
    }

    @Test fun floatCodecSanitizesNonFiniteSamples() {
        val input = ByteBuffer.allocate(12).order(ByteOrder.nativeOrder())
        input.putFloat(-0.5f).putFloat(Float.NaN).putFloat(1.25f)
        input.flip()
        val decoded = FloatArray(3)
        PcmCodec.decodeFloat(input, decoded, 3)
        assertEquals(-0.5f, decoded[0], 0f)
        assertEquals(0f, decoded[1], 0f)
        assertEquals(1.25f, decoded[2], 0f)
    }

    @Test fun partialFloatFrameIsCarriedAcrossInputBuffers() {
        DspEngineBridge.setSettings(
            DspSettings(
                autoLevel = AutoLevelSettings(enabled = false),
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        val processor = CustomDspAudioProcessor()
        try {
            val format = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
            assertEquals(format, processor.configure(format))
            processor.flush()

            val first = ByteBuffer.allocateDirect(3).order(ByteOrder.nativeOrder())
            first.put(0x00).put(0x00).put(0x00).flip()
            processor.queueInput(first)
            assertEquals(0, processor.getOutput().remaining())

            val second = ByteBuffer.allocateDirect(5).order(ByteOrder.nativeOrder())
            second.put(0x3f).put(0x00).put(0x00).put(0x00).put(0x3f).flip()
            processor.queueInput(second)
            val output = processor.getOutput().order(ByteOrder.nativeOrder())
            assertEquals("the split 4-byte sample must be reconstructed with the next frame",
                8, output.remaining())
            assertEquals(0.5f, output.float, 0f)
            assertEquals(0.5f, output.float, 0f)
        } finally {
            processor.reset()
            DspEngineBridge.setSettings(DspSettings())
        }
    }

    @Test fun largeInputUsesFixedReusableOutputBufferWithoutDroppingFrames() {
        DspEngineBridge.setSettings(
            DspSettings(
                autoLevel = AutoLevelSettings(enabled = false),
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        val processor = CustomDspAudioProcessor()
        try {
            val format = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
            assertEquals(format, processor.configure(format))
            processor.flush()

            val sourceFrames = 2_500
            val input = ByteBuffer.allocateDirect(sourceFrames * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
            repeat(sourceFrames) { input.putFloat(0.25f) }
            input.flip()

            var outputFrames = 0
            var reusableOutput: ByteBuffer? = null
            while (input.hasRemaining()) {
                val before = input.position()
                processor.queueInput(input)
                val output = processor.getOutput().order(ByteOrder.nativeOrder())
                assertTrue("each queueInput call must produce one bounded block", output.remaining() > 0)
                assertEquals("output buffer must be preallocated to one DSP block",
                    1_024 * Float.SIZE_BYTES, output.capacity())
                if (reusableOutput == null) reusableOutput = output else {
                    assertTrue("BaseAudioProcessor output storage must be reused", reusableOutput === output)
                }
                outputFrames += output.remaining() / Float.SIZE_BYTES
                while (output.hasRemaining()) assertEquals(0.25f, output.float, 0f)
                assertTrue("queueInput must advance the source buffer", input.position() > before)
            }
            assertEquals(sourceFrames, outputFrames)
        } finally {
            processor.reset()
            DspEngineBridge.setSettings(DspSettings())
        }
    }

    @Test fun newFormatRemainsPendingUntilFlushAndOldBuffersKeepTheirOriginalLayout() {
        DspEngineBridge.setSettings(
            DspSettings(
                autoLevel = AutoLevelSettings(enabled = false),
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        val processor = CustomDspAudioProcessor()
        try {
            val oldFormat = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
            val newFormat = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
            assertEquals(oldFormat, processor.configure(oldFormat))
            processor.flush()

            // Media3 may still deliver old-format input after configure() and before flush().
            assertEquals(newFormat, processor.configure(newFormat))
            val oldInput = ByteBuffer.allocateDirect(2 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
            oldInput.putFloat(0.25f).putFloat(-0.5f).flip()
            processor.queueInput(oldInput)
            val oldOutput = processor.getOutput().order(ByteOrder.nativeOrder())
            assertEquals(2 * Float.SIZE_BYTES, oldOutput.remaining())
            assertEquals(0.25f, oldOutput.float, 0f)
            assertEquals(-0.5f, oldOutput.float, 0f)

            processor.flush()
            val newInput = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
            newInput.putShort(8_000).putShort(-8_000).putShort(16_000).putShort(-16_000).flip()
            processor.queueInput(newInput)
            val newOutput = processor.getOutput().order(ByteOrder.nativeOrder())
            assertEquals(8, newOutput.remaining())
            assertEquals(8_000, newOutput.short.toInt())
            assertEquals(-8_000, newOutput.short.toInt())
            assertEquals(16_000, newOutput.short.toInt())
            assertEquals(-16_000, newOutput.short.toInt())
        } finally {
            processor.reset()
            DspEngineBridge.setSettings(DspSettings())
        }
    }

    @Test
    fun sameFormatFlushPreservesAutoLevelStateAndFormatChangeResetsIt() {
        DspEngineBridge.setSettings(
            DspSettings(limiter = LookaheadLimiterSettings(enabled = false))
        )
        val processor = CustomDspAudioProcessor()
        try {
            val originalFormat = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
            assertEquals(originalFormat, processor.configure(originalFormat))
            processor.flush()

            repeat(180) {
                val input = ByteBuffer.allocateDirect(1_024 * Float.SIZE_BYTES)
                    .order(ByteOrder.nativeOrder())
                repeat(1_024) { input.putFloat(0.6f) }
                input.flip()
                processor.queueInput(input)
                val output = processor.getOutput()
                output.position(output.limit())
            }

            val autoLevel = processorAutoLevelStage(processor)
            val heldGainDb = autoLevel.currentGainDb
            val envelopePower = doubleField(autoLevel, "envelopePower")
            assertTrue("the input programme must establish a held gain", heldGainDb < -0.5f)
            assertTrue("the programme envelope must be initialized", envelopePower > 0.0)

            processor.flush()

            assertEquals(heldGainDb, autoLevel.currentGainDb, 0f)
            assertEquals(envelopePower, doubleField(autoLevel, "envelopePower"), 0.0)
            assertEquals(0, intField(autoLevel, "rmsWindowFrameCount"))

            val changedFormat = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
            assertEquals(changedFormat, processor.configure(changedFormat))
            processor.flush()

            assertEquals(0f, autoLevel.currentGainDb, 0f)
            assertEquals(0.0, doubleField(autoLevel, "envelopePower"), 0.0)
            assertEquals(0, intField(autoLevel, "rmsWindowFrameCount"))
        } finally {
            processor.reset()
            DspEngineBridge.setSettings(DspSettings())
        }
    }

    private fun processorAutoLevelStage(processor: CustomDspAudioProcessor): AutoLevelStage {
        val chain = processor.javaClass.getDeclaredField("chain")
            .apply { isAccessible = true }
            .get(processor)
        return chain.javaClass.getDeclaredField("autoLevel")
            .apply { isAccessible = true }
            .get(chain) as AutoLevelStage
    }

    private fun doubleField(target: Any, name: String): Double =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }.getDouble(target)

    private fun intField(target: Any, name: String): Int =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }.getInt(target)

    @Test fun endOfStreamDrainsLookaheadSamplesAndPreservesTheTrackTail() {
        val settings = DspSettings(
            autoLevel = AutoLevelSettings(enabled = false),
            limiter = LookaheadLimiterSettings(ceilingDbtp = 0f, lookaheadMs = 5f)
        )
        DspEngineBridge.setSettings(settings)
        val processor = CustomDspAudioProcessor()
        try {
            val format = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
            assertEquals(format, processor.configure(format))
            processor.flush()

            val sourceFrames = 64
            val input = ByteBuffer.allocateDirect(sourceFrames * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
            repeat(sourceFrames - 1) { input.putFloat(0f) }
            input.putFloat(0.5f)
            input.flip()

            processor.queueInput(input)
            val immediate = processor.getOutput()
            assertEquals(sourceFrames * Float.SIZE_BYTES, immediate.remaining())
            while (immediate.hasRemaining()) assertEquals(0f, immediate.float, 0f)

            // A UI update after the last audio block must not change the delay
            // configuration needed to drain samples already held by the limiter.
            DspEngineBridge.setSettings(
                settings.copy(limiter = LookaheadLimiterSettings(ceilingDbtp = 0f, lookaheadMs = 1f))
            )
            processor.queueEndOfStream()
            val tail = processor.getOutput()
            assertSame("EOS drain must reuse the preallocated output storage", immediate, tail)
            val lookaheadFrames = 240
            assertEquals(lookaheadFrames * Float.SIZE_BYTES, tail.remaining())
            var finalSample = 0f
            while (tail.hasRemaining()) finalSample = tail.float
            assertEquals(0.5f, finalSample, 0.0001f)
            assertTrue(processor.isEnded())
        } finally {
            processor.reset()
            DspEngineBridge.setSettings(DspSettings())
        }
    }
}

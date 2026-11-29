package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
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
}
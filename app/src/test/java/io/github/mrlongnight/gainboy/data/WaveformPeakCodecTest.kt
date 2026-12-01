package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaveformPeakCodecTest {
    @Test
    fun roundTripsNormalizedPeaksInOrder() {
        val expected = listOf(0f, 0.125f, 0.5f, 1f)
        assertEquals(expected, WaveformPeakCodec.decode(WaveformPeakCodec.encode(expected), expected.size))
    }

    @Test
    fun emptyWaveformUsesAnEmptyBlob() {
        assertEquals(0, WaveformPeakCodec.encode(emptyList()).size)
        assertEquals(emptyList<Float>(), WaveformPeakCodec.decode(byteArrayOf(), 0))
    }

    @Test
    fun malformedBlobAndMismatchedBarCountAreRejected() {
        assertNull(WaveformPeakCodec.decode(byteArrayOf(1, 2, 3), 1))
        assertNull(WaveformPeakCodec.decode(WaveformPeakCodec.encode(listOf(0.5f)), 2))
        assertNull(WaveformPeakCodec.decode(byteArrayOf(), -1))
    }

    @Test
    fun valuesAreClampedAndNonFiniteInputsAreSanitizedBeforePersistence() {
        val encoded = WaveformPeakCodec.encode(listOf(-1f, 2f, Float.NaN))
        assertEquals(listOf(0f, 1f, 0f), WaveformPeakCodec.decode(encoded, 3))
    }
}

package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.math.FftEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class FftEngineTest {
    @Test fun detectsOneHundredHertzTone() {
        val fft = FftEngine()
        fft.configure(48000)
        val left = FloatArray(2048) { sin(2.0 * PI * 100.0 * it / 48000.0).toFloat() }
        fft.processBlock(left, left, left.size, 1)
        assertTrue("dominant bin=\${fft.dominantBin}", kotlin.math.abs(fft.dominantBin - 4) <= 1)
        assertTrue(fft.windowsProcessed == 1L)
    }

    @Test fun detectsOneKilohertzTone() {
        val fft = FftEngine()
        fft.configure(48000)
        val left = FloatArray(2048) { sin(2.0 * PI * 1000.0 * it / 48000.0).toFloat() }
        fft.processBlock(left, left, left.size, 1)
        assertTrue("dominant bin=\${fft.dominantBin}", kotlin.math.abs(fft.dominantBin - 43) <= 1)
        assertTrue(fft.displayBins.any { it > 0.1f })
    }
}
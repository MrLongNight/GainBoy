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

    @Test fun firstFifteenLogBinsCoverTheTwentyToOneHundredHertzSubBassRange() {
        val upperEdgeHz = 20.0 * Math.pow(1000.0, FftEngine.SUB_BASS_DISPLAY_BINS.toDouble() / 64.0)
        assertTrue("sub-bass boundary should be approximately 100 Hz: " + upperEdgeHz, upperEdgeHz in 100.0..102.0)
    }

    @Test fun hannWindowSpectrumMagnitudeIsCalibratedToInputAmplitude() {
        val fft = FftEngine()
        fft.configure(48_000)
        val amplitude = 0.8f
        val bin = 42
        val left = FloatArray(FftEngine.FFT_SIZE) {
            (amplitude * sin(2.0 * PI * bin * it / FftEngine.FFT_SIZE)).toFloat()
        }

        fft.processBlock(left, left, left.size, 1)

        val measured = fft.displayBins.maxOrNull() ?: 0f
        assertTrue("expected calibrated amplitude near $amplitude, measured=$measured", kotlin.math.abs(measured - amplitude) < 0.02f)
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
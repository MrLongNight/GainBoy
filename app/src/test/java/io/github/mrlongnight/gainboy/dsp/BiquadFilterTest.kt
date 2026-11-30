package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.math.BiquadFilter
import io.github.mrlongnight.gainboy.dsp.math.LinkwitzRileyCrossover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

class BiquadFilterTest {
    @Test fun filtersRemainFiniteForImpulseAndSilence() {
        val filter = BiquadFilter()
        filter.setPeaking(48000, 1000f, 6f, 0.8f)
        var i = 0
        while (i < 4096) {
            val input = if (i == 0) 1f else 0f
            assertTrue(filter.process(input).isFinite())
            i++
        }
        filter.reset()
        repeat(128) { assertTrue(filter.process(0f).isFinite()) }
    }

    @Test fun linkwitzRileyBranchesAreFinite() {
        val crossover = LinkwitzRileyCrossover()
        crossover.configure(44100, 1000f)
        var i = 0
        while (i < 4096) {
            val x = sin(2.0 * PI * 500.0 * i / 44100.0).toFloat()
            assertTrue(crossover.processLow(x).isFinite())
            assertTrue(crossover.processHigh(x).isFinite())
            i++
        }
    }

    @Test fun rbjLowShelfHasCookbookTransitionShape() {
        val filter = BiquadFilter()
        filter.setLowShelf(sampleRate = 48_000, frequencyHz = 1_000f, gainDb = 6f)
        assertEquals(5.625f, measureGainDb(filter, 48_000, 500f), 0.12f)
    }

    @Test fun rbjHighShelfHasCookbookTransitionShape() {
        val filter = BiquadFilter()
        filter.setHighShelf(sampleRate = 48_000, frequencyHz = 1_000f, gainDb = 6f)
        assertEquals(5.625f, measureGainDb(filter, 48_000, 2_000f), 0.12f)
    }

    @Test fun extremeShelfSlopeAndGainKeepFiniteNonIdentityCoefficients() {
        val lowShelf = BiquadFilter()
        lowShelf.setLowShelf(sampleRate = 48_000, frequencyHz = 1_000f, gainDb = 24f, slope = 4f)
        val highShelf = BiquadFilter()
        highShelf.setHighShelf(sampleRate = 48_000, frequencyHz = 1_000f, gainDb = -24f, slope = 4f)

        val lowGain = measureGainDb(lowShelf, 48_000, 100f)
        val highGain = measureGainDb(highShelf, 48_000, 10_000f)
        assertTrue("extreme low shelf unexpectedly became identity: $lowGain dB", lowGain > 15f)
        assertTrue("extreme high shelf unexpectedly became identity: $highGain dB", highGain < -15f)
        assertTrue(lowGain.isFinite() && highGain.isFinite())
    }

    private fun measureGainDb(filter: BiquadFilter, sampleRate: Int, frequencyHz: Float): Float {
        var inputPower = 0.0
        var outputPower = 0.0
        val measuredFrames = sampleRate
        val totalFrames = measuredFrames * 2
        var frame = 0
        while (frame < totalFrames) {
            val input = sin(2.0 * PI * frequencyHz * frame / sampleRate).toFloat()
            val output = filter.process(input)
            if (frame >= measuredFrames) {
                inputPower += input.toDouble() * input
                outputPower += output.toDouble() * output
            }
            frame++
        }
        return (10.0 * log10(outputPower / inputPower)).toFloat()
    }
}

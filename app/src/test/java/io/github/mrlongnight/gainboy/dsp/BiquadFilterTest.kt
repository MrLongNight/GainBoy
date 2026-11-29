package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.math.BiquadFilter
import io.github.mrlongnight.gainboy.dsp.math.LinkwitzRileyCrossover
import org.junit.Assert.assertTrue
import org.junit.Test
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
            val x = sin(2.0 * Math.PI * 500.0 * i / 44100.0).toFloat()
            assertTrue(crossover.processLow(x).isFinite())
            assertTrue(crossover.processHigh(x).isFinite())
            i++
        }
    }
}

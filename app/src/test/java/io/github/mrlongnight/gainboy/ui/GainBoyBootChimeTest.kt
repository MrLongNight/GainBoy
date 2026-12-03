package io.github.mrlongnight.gainboy.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class GainBoyBootChimeTest {
    @Test
    fun startupCueUsesAnOriginalMultiNoteEightBitMelody() {
        val melody = GainBoyBootChime.melodyFrequenciesForTest()

        assertTrue(melody.size >= 10)
        assertTrue(melody.distinct().size >= 6)
    }

    @Test
    fun synthesizedStartupCueContainsAudibleSamplesAndLastsAboutOneAndAQuarterSeconds() {
        val samples = GainBoyBootChime.createSamples()
        val durationMs = samples.size * 1_000L / GainBoyBootChime.SAMPLE_RATE

        assertTrue(durationMs in 1_300L..1_600L)
        assertTrue(samples.any { it > 0 })
        assertTrue(samples.any { it < 0 })
    }
}

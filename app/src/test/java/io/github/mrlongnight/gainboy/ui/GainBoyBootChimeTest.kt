package io.github.mrlongnight.gainboy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GainBoyBootChimeTest {
    @Test
    fun startupCueUsesTheOriginalGameBoyTwoToneBootFrequencies() {
        val frequencies = GainBoyBootChime.originalBootFrequenciesForTest()

        assertEquals(2, frequencies.size)
        assertEquals(1_048.576, frequencies[0], 0.001)
        assertEquals(2_080.5, frequencies[1], 0.001)
    }

    @Test
    fun synthesizedBootChimeUsesTheOriginalShortThenFadingHighToneShape() {
        val samples = GainBoyBootChime.createSamples()
        val durationMs = samples.size * 1_000L / GainBoyBootChime.SAMPLE_RATE
        val switchFrame = GainBoyBootChime.SAMPLE_RATE * 150 / 1_000
        val envelopeStepFrames = GainBoyBootChime.SAMPLE_RATE * 46_875 / 1_000_000

        assertEquals(750L, durationMs)
        assertTrue(samples.take(switchFrame).any { it > 0 })
        assertTrue(samples.drop(switchFrame).any { it < 0 })
        assertTrue(samples.last() == 0.toShort())
        assertTrue(samples.take(envelopeStepFrames).maxOf { kotlin.math.abs(it.toInt()) } >
            samples.takeLast(envelopeStepFrames).maxOf { kotlin.math.abs(it.toInt()) })
    }

    @Test
    fun gameIntroSoundtrackContainsAudibleSamplesForTheFullColorSequence() {
        val samples = GainBoyBootChime.createGameIntroSamples()
        val durationMs = samples.size * 1_000L / GainBoyBootChime.SAMPLE_RATE
        val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }

        assertEquals(GainBoyBootChime.GAME_INTRO_DURATION_MS.toLong(), durationMs)
        assertTrue(peak > 1_000)
        assertTrue(samples.any { it > 0 })
        assertTrue(samples.any { it < 0 })
    }
}

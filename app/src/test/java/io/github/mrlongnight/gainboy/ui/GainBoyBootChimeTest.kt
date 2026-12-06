package io.github.mrlongnight.gainboy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class GainBoyBootChimeTest {
    @Test
    fun startupCueUsesTheOriginalGameBoyTwoToneBootFrequencies() {
        val frequencies = GainBoyBootChime.originalBootFrequenciesForTest()
        assertEquals(2, frequencies.size)
        assertEquals(1_048.576, frequencies[0], 0.001)
        assertEquals(2_080.5, frequencies[1], 0.001)
    }

    @Test
    fun synthesizedBootChimeUsesTheSlightlySlowerTwoToneFadeShape() {
        val samples = GainBoyBootChime.createSamples()
        val durationMs = samples.size * 1_000L / GainBoyBootChime.SAMPLE_RATE
        val switchFrame = GainBoyBootChime.SAMPLE_RATE * 165 / 1_000
        val envelopeStepFrames = GainBoyBootChime.SAMPLE_RATE * 51_250 / 1_000_000
        assertEquals(820L, durationMs)
        assertTrue(samples.take(switchFrame).any { it > 0 })
        assertTrue(samples.drop(switchFrame).any { it < 0 })
        assertTrue(samples.last() == 0.toShort())
        assertTrue(samples.take(envelopeStepFrames).maxOf { kotlin.math.abs(it.toInt()) } >
            samples.takeLast(envelopeStepFrames).maxOf { kotlin.math.abs(it.toInt()) })
    }

    @Test
    fun gameIntroSoundtrackUsesItsFullMusicalDurationAndHasHealthyDynamics() {
        val samples = GainBoyBootChime.createGameIntroSamples()
        val durationMs = samples.size * 1_000L / GainBoyBootChime.SAMPLE_RATE
        val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
        val rms = sqrt(samples.sumOf { sample ->
            sample.toDouble() * sample.toDouble()
        } / samples.size)

        assertEquals(7_300L, durationMs)
        assertTrue("The soundtrack should have audible musical energy", rms > 1_000.0)
        assertTrue("The soundtrack should retain clear peaks", peak > 5_000)
        assertTrue("The soundtrack must not hard-clip", peak < Short.MAX_VALUE)
        assertTrue(samples.any { it > 0 })
        assertTrue(samples.any { it < 0 })
    }

    @Test
    fun pixelTransitionSoundIsShortDeterministicAndFadesToSilence() {
        val samples = GainBoyBootChime.createPixelTransitionSamples()
        assertEquals(1_200L, samples.size * 1_000L / GainBoyBootChime.SAMPLE_RATE)
        assertTrue(samples.any { it > 0 })
        assertTrue(samples.any { it < 0 })
        assertEquals(0.toShort(), samples.last())
        assertTrue(samples.contentEquals(GainBoyBootChime.createPixelTransitionSamples()))
    }

    @Test
    fun gameIntroSoundtrackIsDeterministicAcrossPlaybackRuns() {
        val firstPlayback = GainBoyBootChime.createGameIntroSamples()
        val secondPlayback = GainBoyBootChime.createGameIntroSamples()

        assertTrue(firstPlayback.contentEquals(secondPlayback))
    }
}

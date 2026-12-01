package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationTonePlanTest {
    @Test
    fun planContainsEveryLevelAndFrequencyCombinationInStableOrder() {
        assertEquals(9, CalibrationTonePlan.tones.size)
        assertEquals(
            listOf(
                -24f to 100, -24f to 1_000, -24f to 10_000,
                -18f to 100, -18f to 1_000, -18f to 10_000,
                -12f to 100, -12f to 1_000, -12f to 10_000
            ),
            CalibrationTonePlan.tones.map { it.levelDbfs to it.frequencyHz }
        )
    }

    @Test
    fun eachToneLastsTwoSecondsAndSequenceIncludesOnlyInterToneSilence() {
        assertEquals(20_000L, CalibrationTonePlan.totalDurationMillis)
        assertEquals(2_000L, CalibrationTonePlan.TONE_DURATION_MILLIS)
        assertEquals(250L, CalibrationTonePlan.SILENCE_DURATION_MILLIS)
    }

    @Test
    fun toneIndexResolverSkipsSilenceAndStopsAtSequenceEnd() {
        assertEquals(0, CalibrationTonePlan.toneIndexAtPosition(0L))
        assertEquals(0, CalibrationTonePlan.toneIndexAtPosition(1_999L))
        assertEquals(-1, CalibrationTonePlan.toneIndexAtPosition(2_000L))
        assertEquals(-1, CalibrationTonePlan.toneIndexAtPosition(2_249L))
        assertEquals(1, CalibrationTonePlan.toneIndexAtPosition(2_250L))
        assertEquals(8, CalibrationTonePlan.toneIndexAtPosition(18_000L))
        assertEquals(8, CalibrationTonePlan.toneIndexAtPosition(19_999L))
        assertEquals(-1, CalibrationTonePlan.toneIndexAtPosition(20_000L))
    }
}

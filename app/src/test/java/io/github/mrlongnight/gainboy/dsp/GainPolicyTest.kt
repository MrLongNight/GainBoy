package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class GainPolicyTest {
    @Test
    fun fixedPreGainDerivesTheAvailableStaticTrimRange() {
        assertEquals(-6f, GainPolicy.PRE_GAIN_DB, 0f)
        assertEquals(-12f, GainPolicy.MIN_TOTAL_GAIN_DB, 0f)
        assertEquals(18f, GainPolicy.MAX_TOTAL_GAIN_DB, 0f)
        assertEquals(-6f, GainPolicy.MIN_TRIM_DB, 0f)
        assertEquals(24f, GainPolicy.MAX_TRIM_DB, 0f)
    }

    @Test
    fun totalGainClampRejectsNonFiniteAndOutOfRangeRecommendations() {
        assertEquals(-12f, GainPolicy.clampTotalGainDb(-30f), 0f)
        assertEquals(18f, GainPolicy.clampTotalGainDb(30f), 0f)
        assertEquals(0f, GainPolicy.clampTotalGainDb(Float.NaN), 0f)
        assertEquals(0f, GainPolicy.clampTotalGainDb(Float.POSITIVE_INFINITY), 0f)
    }

    @Test
    fun trimClampUsesTheTotalGainRangeRelativeToTheFixedPreGain() {
        assertEquals(-6f, GainPolicy.clampTrimDb(-30f), 0f)
        assertEquals(24f, GainPolicy.clampTrimDb(30f), 0f)
        assertEquals(0f, GainPolicy.clampTrimDb(Float.NaN), 0f)
    }
    @Test
    fun trimClampCanBeCalculatedForAnExplicitDifferentPreGain() {
        assertEquals(18f, GainPolicy.clampTrimDb(30f, preGainDb = 0f), 0f)
        assertEquals(-12f, GainPolicy.clampTrimDb(-30f, preGainDb = 0f), 0f)
    }

}

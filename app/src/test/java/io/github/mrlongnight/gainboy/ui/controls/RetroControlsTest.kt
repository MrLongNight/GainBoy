package io.github.mrlongnight.gainboy.ui.controls

import org.junit.Assert.assertEquals
import org.junit.Test

class RetroControlsTest {
    @Test
    fun mapsContinuousSliderPositionsAcrossTheRequestedRange() {
        assertEquals(-5f, retroSliderValueAtFraction(0.25f, -10f..10f, steps = 0), 0.0001f)
    }

    @Test
    fun snapsDiscreteSliderPositionsToTheNearestStep() {
        assertEquals(5f, retroSliderValueAtFraction(0.38f, 0f..10f, steps = 3), 0.0001f)
    }

    @Test
    fun clampsPointerPositionsAndTreatsNonFiniteInputAsTheMinimum() {
        assertEquals(10f, retroSliderValueAtFraction(2f, 0f..10f, steps = 0), 0f)
        assertEquals(0f, retroSliderValueAtFraction(Float.NaN, 0f..10f, steps = 0), 0f)
    }

    @Test
    fun invalidRangesReturnTheirMinimum() {
        assertEquals(4f, retroSliderValueAtFraction(0.8f, 4f..4f, steps = 4), 0f)
    }
}

package io.github.mrlongnight.gainboy.worker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisProgressThrottlerTest {
    @Test
    fun publishesOnlyChangedPercentagesAndWaitsAtLeastFiveHundredMilliseconds() {
        var now = 1_000L
        val throttler = AnalysisProgressThrottler { now }

        assertTrue(throttler.shouldPublish(0))
        assertFalse(throttler.shouldPublish(0))
        now = 1_200L
        assertFalse(throttler.shouldPublish(1))
        now = 1_499L
        assertFalse(throttler.shouldPublish(2))
        now = 1_500L
        assertTrue(throttler.shouldPublish(3))
        assertFalse(throttler.shouldPublish(3))
    }

    @Test
    fun publishesTheLatestChangedPercentageAfterTheThrottleWindow() {
        var now = 0L
        val throttler = AnalysisProgressThrottler { now }

        assertTrue(throttler.shouldPublish(10))
        now = 100L
        assertFalse(throttler.shouldPublish(11))
        now = 250L
        assertFalse(throttler.shouldPublish(12))
        now = 500L
        assertTrue(throttler.shouldPublish(12))
    }

    @Test
    fun clampsPercentageToZeroThroughOneHundred() {
        var now = 0L
        val throttler = AnalysisProgressThrottler { now }

        assertTrue(throttler.shouldPublish(-5))
        now = 500L
        assertTrue(throttler.shouldPublish(105))
    }
}

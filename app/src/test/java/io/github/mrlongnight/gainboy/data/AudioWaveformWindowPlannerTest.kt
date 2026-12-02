package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioWaveformWindowPlannerTest {
    @Test
    fun twoHourSetGetsDistributedBoundedWindows() {
        val durationUs = 7_200_000_000L
        val windows = AudioWaveformWindowPlanner.create(durationUs)
        assertEquals(144, windows.size)
        windows.forEach { window ->
            assertTrue(window.startUs >= 0L)
            assertTrue(window.endUs <= durationUs)
            assertTrue(window.endUs > window.startUs)
            assertTrue(window.endUs - window.startUs <= AudioWaveformWindowPlanner.MAX_WINDOW_US)
        }
        assertTrue(windows.first().startUs < durationUs / 100L)
        assertTrue(windows.last().startUs > durationUs * 9L / 10L)
    }

    @Test
    fun shortFileUsesAsManyWindowsAsFitWithoutGoingPastEnd() {
        val windows = AudioWaveformWindowPlanner.create(140_000L)
        assertEquals(2, windows.size)
        assertTrue(windows.all { it.endUs <= 140_000L })
    }

    @Test
    fun detailWindowUsesDenseBarsOnlyInsideTheRequestedThirtySeconds() {
        val durationUs = 7_200_000_000L
        val startUs = 3_600_000_000L
        val endUs = startUs + 30_000_000L
        val windows = AudioWaveformWindowPlanner.create(
            durationUs = durationUs,
            requestedBars = 180,
            windowStartUs = startUs,
            windowEndUs = endUs
        )
        assertEquals(180, windows.size)
        assertTrue(windows.all { it.startUs >= startUs && it.endUs <= endUs })
        assertTrue(windows.all { it.endUs - it.startUs <= AudioWaveformWindowPlanner.MAX_WINDOW_US })
        assertTrue(windows.first().startUs < startUs + 1_000_000L)
        assertTrue(windows.last().endUs > endUs - 1_000_000L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownDurationIsRejected() {
        AudioWaveformWindowPlanner.create(0L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun detailWindowOutsideTrackIsRejected() {
        AudioWaveformWindowPlanner.create(10_000_000L, windowStartUs = 5_000_000L, windowEndUs = 11_000_000L)
    }
}

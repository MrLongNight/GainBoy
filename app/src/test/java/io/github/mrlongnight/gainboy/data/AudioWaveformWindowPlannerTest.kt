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

    @Test(expected = IllegalArgumentException::class)
    fun unknownDurationIsRejected() {
        AudioWaveformWindowPlanner.create(0L)
    }
}

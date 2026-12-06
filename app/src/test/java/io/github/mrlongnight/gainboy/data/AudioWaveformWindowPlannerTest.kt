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

    @Test
    fun playbackWindowTracksTheCurrentPositionWithoutCoveringALongSet() {
        val durationMs = 7_200_000L
        val positionMs = 3_600_000L
        val window = AudioWaveformWindowPlanner.playbackWindow(
            durationMs = durationMs,
            positionMs = positionMs,
            requestedWindowDurationMs = 30_000L
        )

        assertEquals(30_000L, window.durationMs)
        assertTrue(window.startMs <= positionMs)
        assertTrue(window.endMs >= positionMs)
        assertTrue(window.startMs > 3_500_000L)
        assertTrue(window.endMs < durationMs)
    }

    @Test
    fun playbackWindowMovesForwardAndStaysInsideTheEndOfTheTrack() {
        val durationMs = 7_200_000L
        val first = AudioWaveformWindowPlanner.playbackWindow(durationMs, 60_000L, 30_000L)
        val later = AudioWaveformWindowPlanner.playbackWindow(durationMs, 600_000L, 30_000L)
        val nearEnd = AudioWaveformWindowPlanner.playbackWindow(durationMs, durationMs, 30_000L)

        assertTrue(later.startMs > first.startMs)
        assertEquals(durationMs, nearEnd.endMs)
        assertEquals(30_000L, nearEnd.durationMs)
    }

    @Test
    fun shortTrackUsesItsWholeDurationOnlyWhenShorterThanTheRequestedWindow() {
        val window = AudioWaveformWindowPlanner.playbackWindow(20_000L, 10_000L, 30_000L)

        assertEquals(0L, window.startMs)
        assertEquals(20_000L, window.endMs)
    }

    @Test
    fun progressAndScrubbingAreRelativeToTheVisibleExcerpt() {
        val startMs = 3_585_000L
        val endMs = 3_615_000L

        assertEquals(
            0.5f,
            AudioWaveformWindowPlanner.progressForPosition(startMs, endMs, 3_600_000L),
            0.0001f
        )
        assertEquals(startMs, AudioWaveformWindowPlanner.positionAtFraction(startMs, endMs, 0f))
        assertEquals(3_600_000L, AudioWaveformWindowPlanner.positionAtFraction(startMs, endMs, 0.5f))
        assertEquals(endMs, AudioWaveformWindowPlanner.positionAtFraction(startMs, endMs, 1f))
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

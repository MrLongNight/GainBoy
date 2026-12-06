package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
import org.junit.Test

class SetAnalysisProgressTest {
    @Test
    fun reportsAtOneSecondIntervalsAndCompletesAtOneHundredPercent() {
        val updates = mutableListOf<Pair<Int, Int>>()
        val progress = SetAnalysisProgress(4_000_000L) { completed, total ->
            updates += completed to total
        }

        progress.update(-1L)
        progress.update(0L)
        progress.update(500_000L)
        progress.update(1_100_000L)
        progress.update(2_900_000L)
        progress.complete()

        assertEquals(
            listOf(0 to 100, 27 to 100, 72 to 100, 100 to 100),
            updates
        )
    }

    @Test
    fun clampsProgressToTheMediaDuration() {
        val updates = mutableListOf<Int>()
        val progress = SetAnalysisProgress(1_000_000L) { completed, _ -> updates += completed }

        progress.update(2_000_000L)

        assertEquals(listOf(100), updates)
    }

    @Test
    fun snapshotShowsElapsedTimeAndAgeOfLastMediaProgressDuringAStall() {
        var now = 1_000L
        val progress = SetAnalysisProgress(10_000_000L, nowMs = { now }) { _, _ -> }

        progress.update(2_000_000L)
        now = 6_000L
        val snapshot = progress.snapshot()

        assertEquals(20, snapshot.percent)
        assertEquals(2_000L, snapshot.mediaPositionMs)
        assertEquals(10_000L, snapshot.durationMs)
        assertEquals(5_000L, snapshot.elapsedMs)
        assertEquals(5_000L, snapshot.lastProgressAgeMs)
    }

    @Test
    fun mediaProgressResetsTheStallAgeWithoutResettingElapsedTime() {
        var now = 0L
        val progress = SetAnalysisProgress(10_000_000L, nowMs = { now }) { _, _ -> }

        progress.update(1_000_000L)
        now = 4_000L
        progress.update(3_000_000L)
        now = 5_000L

        val snapshot = progress.snapshot()

        assertEquals(30, snapshot.percent)
        assertEquals(5_000L, snapshot.elapsedMs)
        assertEquals(1_000L, snapshot.lastProgressAgeMs)
    }
}

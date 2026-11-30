package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SetAnalysisMathTest {
    @Test fun halfScaleSineReportsRmsPeakHeadroomAndTrim() {
        val accumulator = SetAnalysisAccumulator()
        repeat(48000) { index ->
            accumulator.add((0.5 * sin(2.0 * PI * 1000.0 * index / 48000.0)).toFloat())
        }
        val result = accumulator.result(windowsAnalyzed = 3, sampledSeconds = 3f)
        assertEquals(-9.03f, result.rmsDbfs, 0.08f)
        assertEquals(-6.02f, result.peakDbfs, 0.02f)
        assertEquals(6.02f, result.headroomDb, 0.02f)
        assertEquals(-4.28f, result.recommendedTrimDb, 0.1f)
        assertEquals(48000L, result.samplesAnalyzed)
    }

    @Test fun silenceHasSafeFloorAndCappedBoost() {
        val accumulator = SetAnalysisAccumulator()
        repeat(100) { accumulator.add(0f) }
        val result = accumulator.result(1, 0.01f)
        assertEquals(-120f, result.rmsDbfs, 0f)
        assertEquals(12f, result.recommendedTrimDb, 0f)
    }

    @Test fun nonFiniteSamplesAreIgnoredAndTrimIsBounded() {
        val accumulator = SetAnalysisAccumulator()
        accumulator.add(Float.NaN)
        accumulator.add(Float.POSITIVE_INFINITY)
        repeat(32) { accumulator.add(1.5f) }
        val result = accumulator.result(1, 0.01f)
        assertTrue(result.recommendedTrimDb in -12f..12f)
        assertEquals(32L, result.samplesAnalyzed)
    }

    @Test
    fun recommendedBoostNeverPushesAHotTransientAboveMinusOneDbfs() {
        val accumulator = SetAnalysisAccumulator()
        repeat(9_999) { accumulator.add(0.01f) }
        accumulator.add(0.99f)

        val result = accumulator.result(5, 40f)

        assertTrue("quiet average should request a loudness boost", result.estimatedLufs < -30f)
        assertTrue("peak headroom must cap the recommended trim", result.recommendedTrimDb <= result.headroomDb - 1f + 0.001f)
        assertTrue("the recommended trim must remain bounded", result.recommendedTrimDb in -12f..12f)
    }

    @Test fun twoHourSetUsesFiveBoundedRepresentativeWindows() {
        val durationUs = 7_200_000_000L
        val windows = SetAnalysisWindows.create(durationUs)
        assertEquals(5, windows.size)
        windows.forEach { (start, end) ->
            assertTrue(start >= 0L)
            assertTrue(end <= durationUs)
            assertTrue(end - start <= SetAnalysisWindows.WINDOW_US)
        }
        assertTrue(windows.last().first > durationUs / 2L)
        windows.zipWithNext().forEach { (first, second) ->
            assertTrue("two-hour sample windows must not overlap", first.second <= second.first)
        }
    }

    @Test
    fun shortSetUsesFiveDistinctNonOverlappingSamples() {
        val durationUs = 20_000_000L
        val windows = SetAnalysisWindows.create(durationUs)
        assertEquals(5, windows.size)
        windows.zipWithNext().forEach { (first, second) ->
            assertTrue("short-set sample windows must not overlap", first.second <= second.first)
        }
        assertEquals(durationUs, windows.sumOf { it.second - it.first })
        assertEquals(4_000_000L, windows.first().second - windows.first().first)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownDurationCannotFallBackToFullLinearScan() {
        SetAnalysisWindows.create(0L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyAnalysisFailsClearly() {
        SetAnalysisAccumulator().result(0, 0f)
    }
}
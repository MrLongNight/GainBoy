package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmAccumulationProfilerTest {
    @Test
    fun samplesOneFrameAtTheStartAndThenAtTheConfiguredFrameInterval() {
        val profiler = PcmAccumulationProfiler(sampleIntervalFrames = 4_096L)

        assertTrue(profiler.shouldSample(0L))
        assertFalse(profiler.shouldSample(1L))
        assertFalse(profiler.shouldSample(4_095L))
        assertTrue(profiler.shouldSample(4_096L))
        assertFalse(profiler.shouldSample(4_097L))
        assertTrue(profiler.shouldSample(8_192L))
        assertEquals(3L, profiler.snapshot().sampledFrames)
    }

    @Test
    fun accumulatesFilterAndEnergyTimingsIndependentlyAndIgnoresNegativeDurations() {
        val profiler = PcmAccumulationProfiler()
        profiler.recordFilter(1_200L)
        profiler.recordFilter(-1L)
        profiler.recordEnergy(450L)
        profiler.recordEnergy(550L)

        val snapshot = profiler.snapshot()

        assertEquals(0L, snapshot.sampledFrames)
        assertEquals(1_200L, snapshot.filterNanos)
        assertEquals(1_000L, snapshot.energyNanos)
    }
}

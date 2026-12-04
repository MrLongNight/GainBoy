package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LoudnessAccumulatorDiagnosticsTest {
    @Test
    fun derivesMinusTenMinusFifteenAndUngatedLoudnessFromTheSameHistogram() {
        val sampleRate = 8_000
        val accumulator = LoudnessAccumulator(sampleRate, 2)
        addSine(accumulator, sampleRate, seconds = 40, peakAmplitude = 0.1f)
        addSine(accumulator, sampleRate, seconds = 20, peakAmplitude = 0.01995f)

        val result = accumulator.result()

        assertNotNull(result.integratedLufs)
        assertNotNull(result.integratedLufsMinus15)
        assertNotNull(result.integratedLufsWithoutRelativeGate)
        assertTrue(kotlin.math.abs(result.integratedLufs!! - result.integratedLufsMinus15!!) > 0.5f)
        assertEquals(
            result.relativeGateTotalBlocks - result.relativeGateDiscardedBlocks,
            countAcceptedMinusTen(result.relativeGateTotalBlocks, result.relativeGateDiscardedBlocks)
        )
        assertTrue(result.relativeGateDiscardedBlocks > 0L)
        assertTrue(result.relativeGateTotalBlocks > result.relativeGateDiscardedBlocks)
        assertTrue(result.relativeGateDiscardedBlockRatio in 0f..1f)
    }

    @Test
    fun minusTenAndMinusFifteenBothExcludePassageMoreThanFifteenLoudnessUnitsQuieter() {
        val sampleRate = 8_000
        val loudOnly = LoudnessAccumulator(sampleRate, 2)
        addSine(loudOnly, sampleRate, seconds = 40, peakAmplitude = 0.1f)

        val combined = LoudnessAccumulator(sampleRate, 2)
        addSine(combined, sampleRate, seconds = 40, peakAmplitude = 0.1f)
        addSine(combined, sampleRate, seconds = 20, peakAmplitude = 0.00562f)

        val reference = loudOnly.result()
        val result = combined.result()

        assertEquals(reference.integratedLufs!!, result.integratedLufs!!, 0.2f)
        assertEquals(reference.integratedLufs!!, result.integratedLufsMinus15!!, 0.2f)
        assertTrue(result.integratedLufsWithoutRelativeGate!! < result.integratedLufs!! - 0.5f)
        assertTrue(result.relativeGateDiscardedBlocks > 0L)
    }

    @Test
    fun silenceHasNoIntegratedLoudnessOrRejectedBlocks() {
        val result = LoudnessAccumulator(8_000, 2).result()

        assertEquals(null, result.integratedLufs)
        assertEquals(null, result.integratedLufsMinus15)
        assertEquals(null, result.integratedLufsWithoutRelativeGate)
        assertEquals(0L, result.relativeGateDiscardedBlocks)
        assertEquals(0L, result.relativeGateTotalBlocks)
        assertEquals(0f, result.relativeGateDiscardedBlockRatio)
    }

    private fun countAcceptedMinusTen(totalBlocks: Long, discardedBlocks: Long): Long =
        totalBlocks - discardedBlocks

    private fun addSine(
        accumulator: LoudnessAccumulator,
        sampleRate: Int,
        seconds: Int,
        peakAmplitude: Float
    ) {
        val frameCount = sampleRate * seconds
        var frame = 0
        while (frame < frameCount) {
            val phase = 2.0 * PI * 997.0 * frame / sampleRate
            val value = (peakAmplitude * sin(phase)).toFloat()
            accumulator.add(value)
            accumulator.add(value)
            frame++
        }
    }
}

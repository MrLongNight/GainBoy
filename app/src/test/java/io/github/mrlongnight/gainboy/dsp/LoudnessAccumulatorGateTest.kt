package io.github.mrlongnight.gainboy.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class LoudnessAccumulatorGateTest {
    @Test
    fun stereo997HzToneAtMinus23DbfsPeakMeasuresMinus23Lufs() {
        val sampleRate = 24_000
        val peakAmplitude = 10.0.pow(-23.0 / 20.0).toFloat()
        val accumulator = LoudnessAccumulator(sampleRate, 2)
        addStereoTone(accumulator, sampleRate, 4, peakAmplitude)

        val result = accumulator.result()

        assertEquals(-23f, result.integratedLufs!!, 0.1f)
        assertEquals(-23f, result.maxPeakDbfs, 0.02f)
    }

    @Test
    fun passageTwentyFiveDecibelsQuieterIsRemovedByTheRelativeGate() {
        val sampleRate = 24_000
        val accumulator = LoudnessAccumulator(sampleRate, 2)
        addStereoTone(accumulator, sampleRate, 40, 0.1f)
        addStereoTone(accumulator, sampleRate, 20, 10.0.pow(-45.0 / 20.0).toFloat())

        val result = accumulator.result()

        assertEquals(-20f, result.integratedLufs!!, 0.2f)
        assertTrue(result.relativeGateDiscardedBlocks > 0L)
    }

    @Test
    fun passageSixDecibelsQuieterRemainsIncludedInIntegratedLoudness() {
        val sampleRate = 24_000
        val accumulator = LoudnessAccumulator(sampleRate, 2)
        addStereoTone(accumulator, sampleRate, 40, 0.1f)
        addStereoTone(accumulator, sampleRate, 20, 10.0.pow(-26.0 / 20.0).toFloat())

        val result = accumulator.result()

        assertEquals(-21.25f, result.integratedLufs!!, 0.15f)
        assertEquals(0L, result.relativeGateDiscardedBlocks)
    }

    @Test
    fun silenceHasNoIntegratedLoudness() {
        assertNull(LoudnessAccumulator(24_000, 2).result().integratedLufs)
    }

    @Test
    fun monoMatchesStereoWithIdenticalLeftAndRightChannels() {
        val sampleRate = 24_000
        val mono = LoudnessAccumulator(sampleRate, 1)
        val stereo = LoudnessAccumulator(sampleRate, 2)
        val peakAmplitude = 10.0.pow(-23.0 / 20.0)
        val frames = sampleRate * 4
        var frame = 0
        while (frame < frames) {
            val value = (peakAmplitude * sin(2.0 * PI * 997.0 * frame / sampleRate)).toFloat()
            mono.add(value)
            stereo.add(value)
            stereo.add(value)
            frame++
        }

        val monoResult = mono.result()
        val stereoResult = stereo.result()
        assertEquals(stereoResult.integratedLufs!!, monoResult.integratedLufs!!, 0.0001f)
        assertEquals(stereoResult.maxPeakDbfs, monoResult.maxPeakDbfs, 0.0001f)
    }

    @Test
    fun interleavedBlockInputMatchesSampleInputAcrossOddChunkBoundaries() {
        val samples = FloatArray(96_013) { index ->
            when (index % 997) {
                0 -> Float.NaN
                1 -> Float.POSITIVE_INFINITY
                else -> (0.7 * sin(index * 0.071)).toFloat()
            }
        }

        for (channels in 1..3) {
            val sampleBySample = LoudnessAccumulator(8_000, channels)
            for (sample in samples) sampleBySample.add(sample)

            val block = LoudnessAccumulator(8_000, channels)
            val chunkSizes = intArrayOf(1, 3, 257, 1_024, 31)
            var offset = 0
            var chunkIndex = 0
            while (offset < samples.size) {
                val count = minOf(chunkSizes[chunkIndex % chunkSizes.size], samples.size - offset)
                val chunk = samples.copyOfRange(offset, offset + count)
                block.addInterleaved(chunk, count)
                offset += count
                chunkIndex++
            }

            assertEquals("Channel count $channels", sampleBySample.result(), block.result())
        }
    }

    private fun addStereoTone(
        accumulator: LoudnessAccumulator,
        sampleRate: Int,
        seconds: Int,
        peakAmplitude: Float
    ) {
        val frames = sampleRate * seconds
        var frame = 0
        while (frame < frames) {
            val value = (peakAmplitude * sin(2.0 * PI * 997.0 * frame / sampleRate)).toFloat()
            accumulator.add(value)
            accumulator.add(value)
            frame++
        }
    }
}

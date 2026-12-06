package io.github.mrlongnight.gainboy.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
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
    fun fusedMultiplyAddFilterPathMatchesPortableLoudnessWithinHistogramResolution() {
        val sampleRate = 24_000
        val peakAmplitude = 10.0.pow(-23.0 / 20.0).toFloat()
        val portable = LoudnessAccumulator(sampleRate, 2)
        val fused = LoudnessAccumulator.withFusedMultiplyAdd(sampleRate, 2)

        addStereoTone(portable, sampleRate, 4, peakAmplitude)
        addStereoTone(fused, sampleRate, 4, peakAmplitude)

        assertEquals(-23f, fused.result().integratedLufs!!, 0.1f)
        assertEquals(portable.result().integratedLufs!!, fused.result().integratedLufs!!, 0.1f)
        assertEquals(portable.result().maxPeakDbfs, fused.result().maxPeakDbfs, 0.001f)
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

    @Test
    fun pcmConverterDecodesAllSupportedLittleEndianSampleFormats() {
        val floatBuffer = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        floatBuffer.putFloat(0.25f).putFloat(-0.5f).flip()
        assertArrayEquals(
            floatArrayOf(0.25f, -0.5f),
            convertPcm(floatBuffer, PcmSampleEncoding.FLOAT32),
            0.000001f
        )

        val pcm16 = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        pcm16.putShort(Short.MAX_VALUE).putShort(Short.MIN_VALUE).flip()
        assertArrayEquals(
            floatArrayOf(Short.MAX_VALUE / 32768f, -1f),
            convertPcm(pcm16, PcmSampleEncoding.PCM_16_BIT),
            0.000001f
        )

        val pcm8 = ByteBuffer.allocate(3)
        pcm8.put(0).put(128.toByte()).put(255.toByte()).flip()
        assertArrayEquals(
            floatArrayOf(-1f, 0f, 127f / 128f),
            convertPcm(pcm8, PcmSampleEncoding.PCM_8_BIT),
            0.000001f
        )

        val pcm24 = ByteBuffer.allocate(6)
        pcm24.put(0).put(0).put(0x80.toByte())
        pcm24.put(0xFF.toByte()).put(0xFF.toByte()).put(0x7F)
        pcm24.flip()
        assertArrayEquals(
            floatArrayOf(-1f, 8_388_607f / 8_388_608f),
            convertPcm(pcm24, PcmSampleEncoding.PCM_24_BIT_PACKED),
            0.000001f
        )

        val pcm32 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        pcm32.putInt(Int.MIN_VALUE).putInt(Int.MAX_VALUE).flip()
        assertArrayEquals(
            floatArrayOf(-1f, Int.MAX_VALUE / 2_147_483_648f),
            convertPcm(pcm32, PcmSampleEncoding.PCM_32_BIT),
            0.000001f
        )
    }


    @Test
    fun directPcm16AccumulationMatchesFloatConversionAcrossOddChunkBoundaries() {
        val sampleCount = 17_039
        val pcm = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(sampleCount) { index -> pcm.putShort((index * 7_919).toShort()) }
        val bytes = pcm.array()
        val chunkSizes = intArrayOf(1, 257, 1_024, 3, 4_095)

        for (channels in 1..3) {
            val convertedPath = LoudnessAccumulator(8_000, channels)
            val directPath = LoudnessAccumulator(8_000, channels)
            var offset = 0
            var chunkIndex = 0
            while (offset < sampleCount) {
                val count = minOf(chunkSizes[chunkIndex % chunkSizes.size], sampleCount - offset)
                val slice = ByteBuffer.wrap(bytes, offset * 2, count * 2)
                    .slice()
                    .order(ByteOrder.LITTLE_ENDIAN)

                val convertedBuffer = slice.duplicate()
                val floats = FloatArray(count)
                val convertedCount = PcmSampleConverter.convert(
                    convertedBuffer, PcmSampleEncoding.PCM_16_BIT, floats
                )
                convertedPath.addInterleaved(floats, convertedCount)
                directPath.addInterleavedPcm16(slice.duplicate())

                offset += count
                chunkIndex++
            }

            assertEquals("PCM16 direct path, channel count $channels",
                convertedPath.result(), directPath.result())
        }
    }

    private fun convertPcm(buffer: ByteBuffer, encoding: PcmSampleEncoding): FloatArray {
        val samples = FloatArray(PcmSampleConverter.sampleCount(buffer, encoding))
        val count = PcmSampleConverter.convert(buffer, encoding, samples)
        return samples.copyOf(count)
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

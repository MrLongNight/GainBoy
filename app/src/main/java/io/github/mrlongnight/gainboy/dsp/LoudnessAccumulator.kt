package io.github.mrlongnight.gainboy.dsp

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Streaming BS.1770-4 loudness meter.
 *
 * PCM is supplied interleaved. The only retained audio history is one 400-ms energy window;
 * block energies and short-window peaks are accumulated in fixed-size histograms.
 *
 * [Result.maxPeakDbfs] is the peak reference for the set gain: the rarest peaks (0.1 % of the
 * 10-ms windows, at most [MAX_SPARSE_PEAK_DB] below the true maximum) are left to the limiter.
 * Sets shorter than 1000 windows report the exact sample maximum.
 */
class LoudnessAccumulator private constructor(
    private val sampleRate: Int,
    val channelCount: Int,
    useFusedMultiplyAdd: Boolean
) {
    constructor(sampleRate: Int, channelCount: Int) : this(sampleRate, channelCount, false)

    private val applicable = channelCount in 1..2
    private val filters = if (applicable) {
        arrayOf(
            ChannelFilter(sampleRate, useFusedMultiplyAdd),
            ChannelFilter(sampleRate, useFusedMultiplyAdd)
        )
    } else {
        emptyArray()
    }
    private val blockFrames = (sampleRate * BLOCK_SECONDS).roundToInt().coerceAtLeast(1)
    private val hopFrames = (sampleRate * HOP_SECONDS).roundToInt().coerceAtLeast(1)
    private var nextBlockFrame = blockFrames.toLong()
    private val pcmProfiler = PcmAccumulationProfiler()
    private val energyWindow = if (applicable) DoubleArray(blockFrames) else DoubleArray(0)
    private val histogramCounts = LongArray(HISTOGRAM_BINS)
    private val histogramEnergy = DoubleArray(HISTOGRAM_BINS)
    private val peakWindowFrames = (sampleRate / 100).coerceAtLeast(1)
    private val peakHistogram = LongArray(PEAK_BINS)
    private var peakWindowFill = 0
    private var peakWindowMaximum = 0.0
    private var peakWindowCount = 0L
    private var pendingLeftPeak = 0.0

    private var sampleCount = 0L
    val samplesAnalyzed: Long
        get() = sampleCount

    private var frameCount = 0L
    private var channelIndex = 0
    private var pendingLeftPower = 0.0
    private var energyWriteIndex = 0
    private var rollingEnergy = 0.0
    private var maximumPeak = 0.0

    init {
        require(sampleRate > 0) { "Sample rate must be positive" }
        require(channelCount > 0) { "Channel count must be positive" }
    }

    fun add(sample: Float) {
        sampleCount++
        val value = if (sample.isFinite()) sample.toDouble() else 0.0
        maximumPeak = max(maximumPeak, abs(value))

        if (!applicable) {
            channelIndex++
            if (channelIndex == channelCount) {
                channelIndex = 0
                frameCount++
            }
            return
        }

        if (channelCount == 1) {
            val left = filters[0].process(value)
            val right = filters[1].process(value)
            recordFrameEnergy(left * left + right * right, abs(value))
            return
        }

        if (channelIndex == 0) {
            val left = filters[0].process(value)
            pendingLeftPower = left * left
            pendingLeftPeak = abs(value)
            channelIndex = 1
        } else {
            val right = filters[1].process(value)
            recordFrameEnergy(pendingLeftPower + right * right, max(pendingLeftPeak, abs(value)))
            channelIndex = 0
        }
    }

    /**
     * Adds one interleaved PCM block. Stereo samples are processed in pairs so the hot loop
     * avoids the per-sample dispatch and channel-state branches of [add].
     */
    fun addInterleaved(samples: FloatArray, count: Int) {
        require(count in 0..samples.size) { "Sample count must fit the supplied block" }
        if (count == 0) return
        if (!applicable || channelCount > 2) {
            var index = 0
            while (index < count) add(samples[index++])
            return
        }

        if (channelCount == 1) {
            var peak = maximumPeak
            var index = 0
            while (index < count) {
                val raw = samples[index++]
                sampleCount++
                val value = if (raw.isFinite()) raw.toDouble() else 0.0
                peak = max(peak, abs(value))
                val left = filters[0].process(value)
                val right = filters[1].process(value)
                recordFrameEnergy(left * left + right * right, abs(value))
            }
            maximumPeak = peak
            return
        }

        var index = 0
        if (channelIndex == 1) {
            add(samples[index++])
        }
        var peak = maximumPeak
        while (index + 1 < count) {
            val leftRaw = samples[index++]
            val rightRaw = samples[index++]
            sampleCount += 2L
            val leftValue = if (leftRaw.isFinite()) leftRaw.toDouble() else 0.0
            val rightValue = if (rightRaw.isFinite()) rightRaw.toDouble() else 0.0
            val framePeak = max(abs(leftValue), abs(rightValue))
            peak = max(peak, framePeak)
            val left = filters[0].process(leftValue)
            val right = filters[1].process(rightValue)
            recordFrameEnergy(left * left + right * right, framePeak)
        }
        maximumPeak = peak
        if (index < count) add(samples[index])
    }


    /**
     * Fuses little-endian PCM16 conversion with loudness accumulation. This avoids
     * materializing and rereading a FloatArray for the common decoder output format.
     * Float conversion is kept identical to PcmSampleConverter (short / 32768f).
     */
    fun addInterleavedPcm16(buffer: java.nio.ByteBuffer) {
        buffer.order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val count = buffer.remaining() / 2
        if (count == 0) return
        if (!applicable || channelCount > 2) {
            var index = 0
            while (index < count) {
                add(buffer.short / 32768f)
                index++
            }
            return
        }

        if (channelCount == 1) {
            var peak = maximumPeak
            var index = 0
            while (index < count) {
                val raw = buffer.short / 32768f
                sampleCount++
                val value = raw.toDouble()
                peak = max(peak, abs(value))
                val left = filters[0].process(value)
                val right = filters[1].process(value)
                recordFrameEnergy(left * left + right * right, abs(value))
                index++
            }
            maximumPeak = peak
            return
        }

        var index = 0
        if (channelIndex == 1) {
            add(buffer.short / 32768f)
            index++
        }
        var peak = maximumPeak
        while (index + 1 < count) {
            val leftRaw = buffer.short / 32768f
            val rightRaw = buffer.short / 32768f
            sampleCount += 2L
            val leftValue = leftRaw.toDouble()
            val rightValue = rightRaw.toDouble()
            val framePeak = max(abs(leftValue), abs(rightValue))
            peak = max(peak, framePeak)
            val profileFrame = pcmProfiler.shouldSample(frameCount)
            val filterStartedNanos = if (profileFrame) System.nanoTime() else 0L
            val left = filters[0].process(leftValue)
            val right = filters[1].process(rightValue)
            if (profileFrame) pcmProfiler.recordFilter(System.nanoTime() - filterStartedNanos)
            val energyStartedNanos = if (profileFrame) System.nanoTime() else 0L
            recordFrameEnergy(left * left + right * right, framePeak)
            if (profileFrame) pcmProfiler.recordEnergy(System.nanoTime() - energyStartedNanos)
            index += 2
        }
        maximumPeak = peak
        if (index < count) add(buffer.short / 32768f)
    }

    internal fun pcmProfileSnapshot(): PcmAccumulationProfileSnapshot = pcmProfiler.snapshot()

    fun result(): Result {
        val peakDbfs = peakReferenceDbfs()
        if (!applicable) {
            return Result(
                integratedLufs = null,
                maxPeakDbfs = peakDbfs,
                samplesAnalyzed = sampleCount,
                framesAnalyzed = frameCount,
                applicable = false
            )
        }

        var absoluteCount = 0L
        var absoluteEnergy = 0.0
        var bin = 0
        while (bin < HISTOGRAM_BINS) {
            absoluteCount += histogramCounts[bin]
            absoluteEnergy += histogramEnergy[bin]
            bin++
        }
        if (absoluteCount == 0L) {
            return Result(
                integratedLufs = null,
                maxPeakDbfs = peakDbfs,
                samplesAnalyzed = sampleCount,
                framesAnalyzed = frameCount,
                applicable = true
            )
        }

        val preliminaryLufs = SetAnalysisMath.loudnessFromMeanSquare(absoluteEnergy / absoluteCount)
        val minus10 = calculateGatedLoudness(preliminaryLufs - RELATIVE_GATE_10_LU)
        val minus15 = calculateGatedLoudness(preliminaryLufs - RELATIVE_GATE_15_LU)
        val discardedBlocks = absoluteCount - minus10.blockCount
        return Result(
            integratedLufs = minus10.integratedLufs,
            maxPeakDbfs = peakDbfs,
            samplesAnalyzed = sampleCount,
            framesAnalyzed = frameCount,
            applicable = true,
            integratedLufsMinus15 = minus15.integratedLufs,
            integratedLufsWithoutRelativeGate = preliminaryLufs.toFloat(),
            relativeGateDiscardedBlocks = discardedBlocks,
            relativeGateTotalBlocks = absoluteCount,
            relativeGateDiscardedBlockRatio = (discardedBlocks.toDouble() / absoluteCount).toFloat()
        )
    }

    private fun peakReferenceDbfs(): Float {
        val maximumDb = 20.0 * log10(max(maximumPeak, MIN_PEAK))
        // Short signals report the exact maximum: nothing may be left to the limiter there.
        if (!applicable || peakWindowCount < RARE_PEAK_DIVISOR) return maximumDb.toFloat()
        val rareWindows = peakWindowCount / RARE_PEAK_DIVISOR
        var above = 0L
        var bin = PEAK_BINS - 1
        while (bin > 0) {
            above += peakHistogram[bin]
            if (above > rareWindows) break
            bin--
        }
        val percentileDb = MIN_PEAK_BIN_DB + (bin + 1) * PEAK_BIN_WIDTH
        return max(min(percentileDb, maximumDb), maximumDb - MAX_SPARSE_PEAK_DB).toFloat()
    }

    private fun recordFrameEnergy(frameEnergy: Double, framePeak: Double) {
        frameCount++
        if (framePeak > peakWindowMaximum) peakWindowMaximum = framePeak
        peakWindowFill++
        if (peakWindowFill == peakWindowFrames) recordPeakWindow()

        val oldEnergy = energyWindow[energyWriteIndex]
        energyWindow[energyWriteIndex] = frameEnergy
        rollingEnergy += frameEnergy - oldEnergy
        energyWriteIndex++
        if (energyWriteIndex == blockFrames) energyWriteIndex = 0

        if (frameCount >= nextBlockFrame) {
            recordBlock(max(0.0, rollingEnergy / blockFrames))
            nextBlockFrame += hopFrames
        }
    }

    private fun recordPeakWindow() {
        val db = 20.0 * log10(max(peakWindowMaximum, MIN_PEAK))
        val index = floor((db - MIN_PEAK_BIN_DB) / PEAK_BIN_WIDTH).toInt().coerceIn(0, PEAK_BINS - 1)
        peakHistogram[index]++
        peakWindowCount++
        peakWindowFill = 0
        peakWindowMaximum = 0.0
    }

    private fun recordBlock(meanSquare: Double) {
        val loudness = SetAnalysisMath.loudnessFromMeanSquare(meanSquare)
        if (!loudness.isFinite() || loudness < ABSOLUTE_GATE_LUFS) return
        val index = floor((loudness - MIN_HISTOGRAM_LUFS) / HISTOGRAM_BIN_WIDTH)
            .toInt()
            .coerceIn(0, HISTOGRAM_BINS - 1)
        histogramCounts[index]++
        histogramEnergy[index] += meanSquare
    }

    private fun calculateGatedLoudness(relativeGateLufs: Double): GatedLoudness {
        val gateThreshold = max(ABSOLUTE_GATE_LUFS, relativeGateLufs)
        var gatedCount = 0L
        var gatedEnergy = 0.0
        var bin = 0
        while (bin < HISTOGRAM_BINS) {
            val binCenter = MIN_HISTOGRAM_LUFS + (bin + 0.5) * HISTOGRAM_BIN_WIDTH
            if (binCenter >= gateThreshold) {
                gatedCount += histogramCounts[bin]
                gatedEnergy += histogramEnergy[bin]
            }
            bin++
        }
        val integrated = if (gatedCount > 0L) {
            SetAnalysisMath.loudnessFromMeanSquare(gatedEnergy / gatedCount).toFloat()
        } else {
            null
        }
        return GatedLoudness(integrated, gatedCount)
    }

    private data class GatedLoudness(
        val integratedLufs: Float?,
        val blockCount: Long
    )

    data class Result(
        val integratedLufs: Float?,
        val maxPeakDbfs: Float,
        val samplesAnalyzed: Long,
        val framesAnalyzed: Long,
        val applicable: Boolean,
        val integratedLufsMinus15: Float? = null,
        val integratedLufsWithoutRelativeGate: Float? = null,
        val relativeGateDiscardedBlocks: Long = 0L,
        val relativeGateTotalBlocks: Long = 0L,
        val relativeGateDiscardedBlockRatio: Float = 0f
    )

    private class ChannelFilter(sampleRate: Int, useFma: Boolean) {
        private val highShelf = BiquadFilter.highShelf(sampleRate, useFma)
        private val rlbHighPass = BiquadFilter.rlbHighPass(sampleRate, useFma)

        fun process(sample: Double): Double = rlbHighPass.process(highShelf.process(sample))
    }

    companion object {
        internal fun withFusedMultiplyAdd(sampleRate: Int, channelCount: Int) =
            LoudnessAccumulator(sampleRate, channelCount, true)

        private const val BLOCK_SECONDS = 0.4
        private const val HOP_SECONDS = 0.1
        private const val HISTOGRAM_BIN_WIDTH = 0.1
        private const val MIN_HISTOGRAM_LUFS = -70.0
        private const val HISTOGRAM_BINS = 800
        private const val ABSOLUTE_GATE_LUFS = -70.0
        private const val RELATIVE_GATE_10_LU = 10.0
        private const val RELATIVE_GATE_15_LU = 15.0
        private const val MIN_PEAK = 1e-6
        private const val PEAK_BINS = 700
        private const val PEAK_BIN_WIDTH = 0.1
        private const val MIN_PEAK_BIN_DB = -60.0
        private const val RARE_PEAK_DIVISOR = 1_000L
        // With the default 1 dB limiter budget this keeps the reduction at about 3 dB at most.
        private const val MAX_SPARSE_PEAK_DB = 2.5
    }
}

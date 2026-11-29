package io.github.mrlongnight.gainboy.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Pure sample accumulator shared by the Android decoder and deterministic JVM tests. */
class SetAnalysisAccumulator {
    private var sumSquares = 0.0
    private var peak = 0f
    private var sampleCount = 0L

    fun add(sample: Float) {
        if (!sample.isFinite()) return
        val magnitude = abs(sample)
        if (magnitude > peak) peak = magnitude
        sumSquares += sample.toDouble() * sample.toDouble()
        sampleCount++
    }

    fun result(windowsAnalyzed: Int, sampledSeconds: Float, targetLufs: Float = -14f): SetAnalysisResult {
        require(sampleCount > 0L) { "No decodable PCM samples were found" }
        val rms = sqrt(sumSquares / sampleCount).toFloat()
        val rmsDb = 20f * log10(max(rms, 1e-6f))
        val estimatedLufs = rmsDb - LUFS_RMS_OFFSET
        val peakDb = 20f * log10(max(peak, 1e-6f))
        return SetAnalysisResult(
            estimatedLufs = estimatedLufs,
            rmsDbfs = rmsDb,
            peakDbfs = peakDb,
            headroomDb = -peakDb,
            recommendedTrimDb = (targetLufs - estimatedLufs).coerceIn(-12f, 12f),
            samplesAnalyzed = sampleCount,
            windowsAnalyzed = windowsAnalyzed,
            sampledSeconds = sampledSeconds
        )
    }

    private companion object {
        const val LUFS_RMS_OFFSET = 0.691f
    }
}
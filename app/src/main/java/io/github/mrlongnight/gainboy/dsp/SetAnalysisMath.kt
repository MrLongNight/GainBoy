package io.github.mrlongnight.gainboy.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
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
        val headroomDb = -peakDb
        val loudnessTrimDb = targetLufs - estimatedLufs
        // Do not chase the loudness target past a -1 dBFS peak ceiling.
        val peakSafeTrimDb = headroomDb - PEAK_SAFETY_MARGIN_DB
        val recommendedTrimDb = min(loudnessTrimDb, peakSafeTrimDb).coerceIn(-12f, 12f)
        return SetAnalysisResult(
            estimatedLufs = estimatedLufs,
            rmsDbfs = rmsDb,
            peakDbfs = peakDb,
            headroomDb = headroomDb,
            recommendedTrimDb = recommendedTrimDb,
            samplesAnalyzed = sampleCount,
            windowsAnalyzed = windowsAnalyzed,
            sampledSeconds = sampledSeconds
        )
    }

    private companion object {
        const val LUFS_RMS_OFFSET = 0.691f
        const val PEAK_SAFETY_MARGIN_DB = 1f
    }
}

/** Pure window planner; unknown duration must never fall back to a full linear scan. */
internal object SetAnalysisWindows {
    const val WINDOW_US = 8_000_000L
    private const val WINDOW_COUNT = 5

    fun create(durationUs: Long): List<Pair<Long, Long>> {
        require(durationUs > 0L) { "Audio duration is unavailable for representative sampling" }
        if (durationUs <= WINDOW_US) return listOf(0L to durationUs)

        // Sample the centre of each quintile. Windows never overlap, even for sets shorter than 40 seconds.
        val windows = ArrayList<Pair<Long, Long>>(WINDOW_COUNT)
        var index = 0
        while (index < WINDOW_COUNT) {
            val segmentStart = durationUs * index / WINDOW_COUNT
            val segmentEnd = durationUs * (index + 1) / WINDOW_COUNT
            val segmentLength = segmentEnd - segmentStart
            val windowLength = minOf(WINDOW_US, segmentLength)
            val start = segmentStart + (segmentLength - windowLength) / 2L
            windows.add(start to (start + windowLength))
            index++
        }
        return windows
    }
}

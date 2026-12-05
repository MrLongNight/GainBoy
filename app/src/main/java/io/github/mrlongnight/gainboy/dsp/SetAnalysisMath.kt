package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import kotlin.math.log10
import kotlin.math.min

/** Shared BS.1770 loudness conversion used by the streaming accumulator. */
internal object SetAnalysisMath {
    fun loudnessFromMeanSquare(meanSquare: Double): Double {
        if (!meanSquare.isFinite() || meanSquare <= 0.0) return Double.NEGATIVE_INFINITY
        return -0.691 + 10.0 * log10(meanSquare)
    }

    fun calculateStaticTrimDb(
        integratedLufs: Float?,
        maxPeakDbfs: Float,
        targetLufs: Float,
        ceilingDb: Float,
        allowedLimiterGrDb: Float,
        preGainDb: Float = 0f
    ): Float {
        val integrated = integratedLufs?.takeIf { it.isFinite() } ?: return 0f
        if (
            !maxPeakDbfs.isFinite() ||
            !targetLufs.isFinite() ||
            !ceilingDb.isFinite() ||
            !allowedLimiterGrDb.isFinite() ||
            !preGainDb.isFinite()
        ) {
            return 0f
        }
        val loudnessGainDb = targetLufs - integrated
        val peakGainDb = ceilingDb - maxPeakDbfs - 0.5f + allowedLimiterGrDb.coerceAtLeast(0f)
        val requestedTotalGainDb = min(loudnessGainDb, peakGainDb)
        return GainPolicy.clampTrimDb(requestedTotalGainDb - preGainDb, preGainDb)
    }
}

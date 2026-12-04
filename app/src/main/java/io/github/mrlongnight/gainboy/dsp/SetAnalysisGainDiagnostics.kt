package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.min

/** Applies the existing static-trim math to runtime diagnostics for an auditable boundary label. */
internal object SetAnalysisGainDiagnostics {
    fun attach(diagnostics: SetAnalysisDiagnostics, settings: DspSettings): SetAnalysisDiagnostics {
        val integrated = diagnostics.integratedLufsMinus10?.takeIf { it.isFinite() }
            ?: return diagnostics.copy(calculatedTrimDb = 0f, activeGainLimit = null)
        val peak = diagnostics.maxPeakDbfs
        val target = settings.targetLufs
        val ceiling = settings.limiter.ceilingDbtp
        val limiterBudget = settings.allowedLimiterGrDb
        if (!peak.isFinite() || !target.isFinite() || !ceiling.isFinite() || !limiterBudget.isFinite()) {
            return diagnostics.copy(calculatedTrimDb = 0f, activeGainLimit = null)
        }

        val loudnessGainDb = target - integrated
        val peakGainDb = ceiling - peak - 0.5f + limiterBudget.coerceAtLeast(0f)
        val requestedGainDb = min(loudnessGainDb, peakGainDb)
        val activeLimit = when {
            requestedGainDb < MIN_TOTAL_GAIN_DB || requestedGainDb > MAX_TOTAL_GAIN_DB -> "CLAMP"
            loudnessGainDb <= peakGainDb -> "LOUDNESS"
            else -> "PEAK"
        }
        val trimDb = SetAnalysisMath.calculateStaticTrimDb(
            integratedLufs = integrated,
            maxPeakDbfs = peak,
            targetLufs = target,
            ceilingDb = ceiling,
            allowedLimiterGrDb = limiterBudget
        )
        return diagnostics.copy(calculatedTrimDb = trimDb, activeGainLimit = activeLimit)
    }

    private const val MIN_TOTAL_GAIN_DB = -12f
    private const val MAX_TOTAL_GAIN_DB = 18f
}

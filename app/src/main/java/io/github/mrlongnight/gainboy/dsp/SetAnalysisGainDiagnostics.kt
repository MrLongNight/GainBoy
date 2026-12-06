package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import kotlin.math.min

/** Applies the existing static-trim math to runtime diagnostics for an auditable boundary label. */
internal object SetAnalysisGainDiagnostics {
    fun attach(diagnostics: SetAnalysisDiagnostics, settings: DspSettings): SetAnalysisDiagnostics {
        val integrated = diagnostics.integratedLufsMinus10
        val trimDb = SetAnalysisMath.calculateStaticTrimDb(
            integratedLufs = integrated,
            maxPeakDbfs = diagnostics.maxPeakDbfs,
            targetLufs = settings.targetLufs,
            ceilingDb = settings.limiter.ceilingDbtp,
            allowedLimiterGrDb = settings.allowedLimiterGrDb,
            preGainDb = GainPolicy.PRE_GAIN_DB
        )
        return diagnostics.copy(
            calculatedTrimDb = trimDb,
            activeGainLimit = activeLimit(integrated, diagnostics.maxPeakDbfs, settings)
        )
    }

    fun activeLimit(integratedLufs: Float?, maxPeakDbfs: Float, settings: DspSettings): String? {
        val integrated = integratedLufs?.takeIf { it.isFinite() } ?: return null
        val target = settings.targetLufs
        val ceiling = settings.limiter.ceilingDbtp
        val limiterBudget = settings.allowedLimiterGrDb
        if (!maxPeakDbfs.isFinite() || !target.isFinite() || !ceiling.isFinite() || !limiterBudget.isFinite()) {
            return null
        }
        val loudnessGainDb = target - integrated
        val peakGainDb = ceiling - maxPeakDbfs - 0.5f + limiterBudget.coerceAtLeast(0f)
        val requestedGainDb = min(loudnessGainDb, peakGainDb)
        return when {
            requestedGainDb < GainPolicy.MIN_TOTAL_GAIN_DB || requestedGainDb > GainPolicy.MAX_TOTAL_GAIN_DB -> "CLAMP"
            loudnessGainDb <= peakGainDb -> "LOUDNESS"
            else -> "PEAK"
        }
    }

}

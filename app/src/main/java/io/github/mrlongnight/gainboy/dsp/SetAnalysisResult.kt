package io.github.mrlongnight.gainboy.dsp

/** Raw full-set analysis measurements; playback trim is derived from these values and current settings. */
data class SetAnalysisResult(
    val integratedLufs: Float?,
    val maxPeakDbfs: Float,
    val durationMs: Long,
    val samplesAnalyzed: Long,
    val loudnessApplicable: Boolean,
    /** Runtime diagnostics only; never included in the Room cache entity. */
    val diagnostics: SetAnalysisDiagnostics? = null
)

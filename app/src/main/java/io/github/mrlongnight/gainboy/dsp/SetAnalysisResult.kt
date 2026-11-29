package io.github.mrlongnight.gainboy.dsp

data class SetAnalysisResult(
    val estimatedLufs: Float,
    val rmsDbfs: Float,
    val peakDbfs: Float,
    val headroomDb: Float,
    val recommendedTrimDb: Float,
    val samplesAnalyzed: Long,
    val windowsAnalyzed: Int,
    val sampledSeconds: Float
)
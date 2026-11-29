package io.github.mrlongnight.gainboy.dsp.model

import kotlinx.serialization.Serializable

@Serializable
data class DspMetering(
    val fftBins: List<Float> = emptyList(),
    val inputPeakL: Float = 0f, val inputPeakR: Float = 0f,
    val outputPeakL: Float = 0f, val outputPeakR: Float = 0f,
    val inputRmsL: Float = 0f, val inputRmsR: Float = 0f,
    val outputRmsL: Float = 0f, val outputRmsR: Float = 0f,
    val shortTermLufs: Float = -120f,
    val limiterGainReductionDb: Float = 0f,
    val agcGainDb: Float = 0f,
    val balancerGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val breakFreeze: Boolean = false,
    val bandKillFreeze: List<Boolean> = listOf(false, false, false, false, false)
)

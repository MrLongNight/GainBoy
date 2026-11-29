package io.github.mrlongnight.gainboy.dsp.model

/**
 * Read-only view over a reusable, preallocated DSP telemetry snapshot.
 *
 * The arrays are owned by the publisher and must only be read by UI code.
 * Implementations are reused; callers must not retain or mutate their arrays.
 */
interface DspMetering {
    val fftBins: FloatArray
    val inputPeakL: Float
    val inputPeakR: Float
    val outputPeakL: Float
    val outputPeakR: Float
    val inputRmsL: Float
    val inputRmsR: Float
    val outputRmsL: Float
    val outputRmsR: Float
    val shortTermLufs: Float
    val limiterGainReductionDb: Float
    val agcGainDb: Float
    val balancerGainsDb: FloatArray
    val breakFreeze: Boolean
    val bandKillFreeze: BooleanArray

    companion object {
        /** One stable silent snapshot used before the audio engine is attached and while it is stopped. */
        val EMPTY: DspMetering = EmptyDspMetering
    }
}

private object EmptyDspMetering : DspMetering {
    override val fftBins = FloatArray(64)
    override val balancerGainsDb = FloatArray(5)
    override val bandKillFreeze = BooleanArray(5)
    override val inputPeakL = 0f
    override val inputPeakR = 0f
    override val outputPeakL = 0f
    override val outputPeakR = 0f
    override val inputRmsL = 0f
    override val inputRmsR = 0f
    override val outputRmsL = 0f
    override val outputRmsR = 0f
    override val shortTermLufs = -120f
    override val limiterGainReductionDb = 0f
    override val agcGainDb = 0f
    override val breakFreeze = false
}

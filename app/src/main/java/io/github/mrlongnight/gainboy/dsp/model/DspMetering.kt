package io.github.mrlongnight.gainboy.dsp.model

/**
 * Read-only view over a reusable DSP telemetry snapshot.
 *
 * Engine-owned instances are borrowed views and must not be retained. UI code receives
 * preallocated, UI-owned copies so the audio thread can never mutate data during drawing.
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
    val trimGainDb: Float

    companion object {
        val EMPTY: DspMetering = EmptyDspMetering
    }
}

/** Fixed-size destination for allocation-free, consistent copies of live meter data. */
class DspMeteringSnapshot : DspMetering {
    override val fftBins = FloatArray(64)
    override var inputPeakL = 0f
    override var inputPeakR = 0f
    override var outputPeakL = 0f
    override var outputPeakR = 0f
    override var inputRmsL = 0f
    override var inputRmsR = 0f
    override var outputRmsL = 0f
    override var outputRmsR = 0f
    override var shortTermLufs = -120f
    override var limiterGainReductionDb = 0f
    override var trimGainDb = 0f

    fun copyFrom(source: DspMetering) {
        source.fftBins.copyInto(fftBins, endIndex = minOf(source.fftBins.size, fftBins.size))
        if (source.fftBins.size < fftBins.size) fftBins.fill(0f, source.fftBins.size)
        inputPeakL = source.inputPeakL
        inputPeakR = source.inputPeakR
        outputPeakL = source.outputPeakL
        outputPeakR = source.outputPeakR
        inputRmsL = source.inputRmsL
        inputRmsR = source.inputRmsR
        outputRmsL = source.outputRmsL
        outputRmsR = source.outputRmsR
        shortTermLufs = source.shortTermLufs
        limiterGainReductionDb = source.limiterGainReductionDb
        trimGainDb = source.trimGainDb
    }
}

private object EmptyDspMetering : DspMetering {
    override val fftBins = FloatArray(64)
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
    override val trimGainDb = 0f
}

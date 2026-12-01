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
    val autoLevelGainDb: Float
    val agcGainDb: Float
    val balancerGainsDb: FloatArray
    val breakFreeze: Boolean
    val bandKillFreeze: BooleanArray

    companion object {
        val EMPTY: DspMetering = EmptyDspMetering
    }
}

/** Fixed-size destination for allocation-free, consistent copies of live meter data. */
class DspMeteringSnapshot : DspMetering {
    override val fftBins = FloatArray(64)
    override val balancerGainsDb = FloatArray(5)
    override val bandKillFreeze = BooleanArray(5)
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
    override var autoLevelGainDb = 0f
    override var agcGainDb = 0f
    override var breakFreeze = false

    fun copyFrom(source: DspMetering) {
        source.fftBins.copyInto(fftBins, endIndex = minOf(source.fftBins.size, fftBins.size))
        if (source.fftBins.size < fftBins.size) fftBins.fill(0f, source.fftBins.size)
        source.balancerGainsDb.copyInto(
            balancerGainsDb,
            endIndex = minOf(source.balancerGainsDb.size, balancerGainsDb.size)
        )
        if (source.balancerGainsDb.size < balancerGainsDb.size) {
            balancerGainsDb.fill(0f, source.balancerGainsDb.size)
        }
        source.bandKillFreeze.copyInto(
            bandKillFreeze,
            endIndex = minOf(source.bandKillFreeze.size, bandKillFreeze.size)
        )
        if (source.bandKillFreeze.size < bandKillFreeze.size) {
            bandKillFreeze.fill(false, source.bandKillFreeze.size)
        }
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
        autoLevelGainDb = source.autoLevelGainDb
        agcGainDb = source.agcGainDb
        breakFreeze = source.breakFreeze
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
    override val autoLevelGainDb = 0f
    override val agcGainDb = 0f
    override val breakFreeze = false
}
package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.math.BiquadFilter
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** Static EQ with fixed, preallocated filter topology and smoothed gain parameters. */
class StaticEqStage : DspStage {
    private val shelfL = BiquadFilter()
    private val shelfR = BiquadFilter()
    private val bandL = Array(4) { BiquadFilter() }
    private val bandR = Array(4) { BiquadFilter() }
    private val smoothedBand = FloatArray(5)
    private val lastAppliedBandGain = FloatArray(4) { Float.NaN }
    private val lastAppliedBandHz = FloatArray(4) { Float.NaN }
    private val lastAppliedBandQ = FloatArray(4) { Float.NaN }
    private var sampleRate = 48000
    private var channelCount = 2
    private var lastAppliedShelfDb = Float.NaN
    private var lastAppliedShelfHz = Float.NaN
    private var smoothing = 0.02f

    internal val coefficientUpdateCount: Int
        get() = shelfL.coefficientUpdateCount + shelfR.coefficientUpdateCount +
            bandL[0].coefficientUpdateCount + bandR[0].coefficientUpdateCount +
            bandL[1].coefficientUpdateCount + bandR[1].coefficientUpdateCount +
            bandL[2].coefficientUpdateCount + bandR[2].coefficientUpdateCount +
            bandL[3].coefficientUpdateCount + bandR[3].coefficientUpdateCount

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        shelfL.reset(); shelfR.reset()
        for (i in 0..3) { bandL[i].reset(); bandR[i].reset() }
        lastAppliedShelfDb = Float.NaN
        lastAppliedShelfHz = Float.NaN
        lastAppliedBandGain.fill(Float.NaN)
        lastAppliedBandHz.fill(Float.NaN)
        lastAppliedBandQ.fill(Float.NaN)
        smoothing = (1f - exp(-128f / (this.sampleRate * 0.035f))).coerceIn(0.001f, 1f)
    }

    override fun reset() {
        shelfL.reset(); shelfR.reset()
        for (i in 0..3) { bandL[i].reset(); bandR[i].reset() }
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val eq = settings.staticEq
        if (!eq.enabled || frameCount <= 0) return

        val shelf = finite(eq.subBassShelfDb).coerceIn(-18f, 18f)
        val shelfHz = finite(eq.subBassShelfHz).coerceIn(20f, sampleRate * 0.4f)
        smoothedBand[0] += (shelf - smoothedBand[0]) * smoothing
        if (needsCoefficientUpdate(smoothedBand[0], lastAppliedShelfDb) || shelfHz != lastAppliedShelfHz) {
            shelfL.setLowShelf(sampleRate, shelfHz, smoothedBand[0])
            shelfR.setLowShelf(sampleRate, shelfHz, smoothedBand[0])
            lastAppliedShelfDb = smoothedBand[0]
            lastAppliedShelfHz = shelfHz
        }

        var i = 0
        while (i < frameCount) {
            left[i] = shelfL.process(left[i])
            if (channelCount > 1) right[i] = shelfR.process(right[i])
            i++
        }

        var band = 0
        while (band < 4) {
            val model = if (band < eq.bands.size) eq.bands[band] else null
            val target = if (model != null && model.enabled) finite(model.gainDb).coerceIn(-18f, 18f) else 0f
            val hz = if (model != null) finite(model.frequencyHz).coerceIn(20f, sampleRate * 0.45f) else 1000f
            val q = if (model != null) finite(model.q).coerceIn(0.2f, 10f) else 0.707f
            val smoothed = smoothedBand[band + 1] + (target - smoothedBand[band + 1]) * smoothing
            smoothedBand[band + 1] = smoothed
            if (needsCoefficientUpdate(smoothed, lastAppliedBandGain[band]) ||
                hz != lastAppliedBandHz[band] || q != lastAppliedBandQ[band]
            ) {
                bandL[band].setPeaking(sampleRate, hz, smoothed, q)
                bandR[band].setPeaking(sampleRate, hz, smoothed, q)
                lastAppliedBandGain[band] = smoothed
                lastAppliedBandHz[band] = hz
                lastAppliedBandQ[band] = q
            }
            i = 0
            while (i < frameCount) {
                left[i] = bandL[band].process(left[i])
                if (channelCount > 1) right[i] = bandR[band].process(right[i])
                i++
            }
            band++
        }
    }

    private fun needsCoefficientUpdate(value: Float, applied: Float): Boolean =
        !applied.isFinite() || abs(value - applied) >= MIN_COEFFICIENT_STEP_DB

    private fun finite(value: Float) = if (value.isFinite()) value else 0f

    private companion object {
        const val MIN_COEFFICIENT_STEP_DB = 0.005f
    }
}

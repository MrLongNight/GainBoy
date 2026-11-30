package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.math.BiquadFilter
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.abs
import kotlin.math.exp

/** Static EQ with fixed, preallocated filter topology and smoothed gain parameters. */
class StaticEqStage : DspStage {
    private val shelfL = BiquadFilter()
    private val shelfR = BiquadFilter()
    private val bandL = Array(4) { BiquadFilter() }
    private val bandR = Array(4) { BiquadFilter() }
    private val smoothedBand = FloatArray(5)
    private var sampleRate = 48000
    private var channelCount = 2
    private var appliedShelfGain = Float.NaN
    private var appliedShelfHz = Float.NaN
    private val appliedGain = FloatArray(4) { Float.NaN }
    private val appliedHz = FloatArray(4) { Float.NaN }
    private val appliedQ = FloatArray(4) { Float.NaN }
    private var wasEnabled = false

    /** Counts coefficient recalculations; stays constant once parameter smoothing has settled. */
    var coefficientUpdateCount: Int = 0
        private set

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        reset()
        appliedShelfGain = Float.NaN
        appliedShelfHz = Float.NaN
        for (i in 0..3) { appliedGain[i] = Float.NaN; appliedHz[i] = Float.NaN; appliedQ[i] = Float.NaN }
    }

    override fun reset() {
        shelfL.reset(); shelfR.reset()
        for (i in 0..3) { bandL[i].reset(); bandR[i].reset() }
        wasEnabled = false
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val eq = settings.staticEq
        if (!eq.enabled) {
            if (wasEnabled) reset()
            return
        }
        wasEnabled = true
        if (frameCount <= 0) return
        val coeff = 1f - exp(-frameCount.toFloat() / (sampleRate * SMOOTHING_SECONDS))
        val shelfHz = finiteOr(eq.subBassShelfHz, DEFAULT_SUB_BASS_SHELF_HZ)
            .coerceIn(20f, sampleRate * 0.4f)
        smoothedBand[0] = approach(smoothedBand[0], finite(eq.subBassShelfDb).coerceIn(-18f, 18f), coeff)
        if (smoothedBand[0] != appliedShelfGain || shelfHz != appliedShelfHz) {
            shelfL.setLowShelf(sampleRate, shelfHz, smoothedBand[0])
            shelfR.setLowShelf(sampleRate, shelfHz, smoothedBand[0])
            appliedShelfGain = smoothedBand[0]
            appliedShelfHz = shelfHz
            coefficientUpdateCount++
        }
        var i: Int
        // A settled 0 dB section is an exact identity filter, so it is skipped entirely.
        if (smoothedBand[0] != 0f) {
            i = 0
            while (i < frameCount) {
                left[i] = shelfL.process(left[i])
                if (channelCount > 1) right[i] = shelfR.process(right[i])
                i++
            }
        }
        var band = 0
        while (band < 4) {
            val model = if (band < eq.bands.size) eq.bands[band] else null
            val target = if (model != null && model.enabled) finite(model.gainDb).coerceIn(-18f, 18f) else 0f
            val slot = band + 1
            smoothedBand[slot] = approach(smoothedBand[slot], target, coeff)
            val hz = if (model != null) {
                finiteOr(model.frequencyHz, defaultBandFrequency(band)).coerceIn(20f, sampleRate * 0.45f)
            } else {
                1000f
            }
            val q = if (model != null) {
                finiteOr(model.q, DEFAULT_BAND_Q).coerceIn(0.2f, 10f)
            } else {
                DEFAULT_BAND_Q
            }
            if (smoothedBand[slot] != appliedGain[band] || hz != appliedHz[band] || q != appliedQ[band]) {
                bandL[band].setPeaking(sampleRate, hz, smoothedBand[slot], q)
                bandR[band].setPeaking(sampleRate, hz, smoothedBand[slot], q)
                appliedGain[band] = smoothedBand[slot]
                appliedHz[band] = hz
                appliedQ[band] = q
                coefficientUpdateCount++
            }
            if (smoothedBand[slot] != 0f) {
                i = 0
                while (i < frameCount) {
                    left[i] = bandL[band].process(left[i])
                    if (channelCount > 1) right[i] = bandR[band].process(right[i])
                    i++
                }
            }
            band++
        }
    }

    /** One-pole approach that snaps to the target once within SETTLE_DB, so smoothing always terminates. */
    private fun approach(current: Float, target: Float, coeff: Float): Float {
        val next = current + (target - current) * coeff
        return if (abs(target - next) < SETTLE_DB) target else next
    }

    private fun finite(value: Float) = if (value.isFinite()) value else 0f
    private fun finiteOr(value: Float, fallback: Float) = if (value.isFinite()) value else fallback

    private fun defaultBandFrequency(index: Int): Float = when (index) {
        0 -> 120f
        1 -> 800f
        2 -> 3500f
        else -> 10_000f
    }

    private companion object {
        const val SMOOTHING_SECONDS = 0.035f
        const val SETTLE_DB = 0.001f
        const val DEFAULT_SUB_BASS_SHELF_HZ = 55f
        const val DEFAULT_BAND_Q = 0.707f
    }
}

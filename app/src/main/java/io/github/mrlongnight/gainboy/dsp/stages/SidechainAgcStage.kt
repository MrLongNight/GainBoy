package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.math.BiquadFilter
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.math.pow

/** Slow loudness rider; its detector is high-passed so sub bass cannot dominate the sidechain. */
class SidechainAgcStage : DspStage {
    private val highPassL = BiquadFilter()
    private val highPassR = BiquadFilter()
    private var sampleRate = 48000
    private var channelCount = 2
    private var gain = 1f
    private var gainDb = 0f
    private var appliedHpHz = Float.NaN

    val currentGainDb: Float get() = gainDb
    /** Counts biquad coefficient recalculations (one per channel); stays constant while the HPF setting is unchanged. */
    var highPassCoefficientUpdateCount: Int = 0
        private set

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        appliedHpHz = Float.NaN
        reset()
    }

    override fun reset() {
        highPassL.reset(); highPassR.reset()
        gain = 1f; gainDb = 0f
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val p = settings.sidechainAgc
        if (!p.enabled || frameCount <= 0) return
        val hp = p.sidechainHpfHz.coerceIn(30f, sampleRate * 0.4f)
        if (hp != appliedHpHz) {
            highPassL.setHighPass(sampleRate, hp); highPassR.setHighPass(sampleRate, hp)
            appliedHpHz = hp
            highPassCoefficientUpdateCount += 2
        }
        var sum = 0.0
        var i = 0
        while (i < frameCount) {
            val l = highPassL.process(finite(left[i]))
            val r = if (channelCount > 1) highPassR.process(finite(right[i])) else l
            sum += l.toDouble() * l + r.toDouble() * r
            i++
        }
        val rms = sqrt(sum / (frameCount * 2.0)).coerceAtLeast(1e-6)
        val levelDb = (20.0 * log10(rms)).toFloat()
        val startGain = gain
        // Below the freeze threshold the gain is held (not dropped back to unity) and still applied.
        if (levelDb.isFinite() && levelDb >= p.freezeThresholdDb) {
            val targetLevelDb = (p.targetRmsDb + p.targetLufs - 3f) * 0.5f
            val targetDb = (targetLevelDb - levelDb).coerceIn(0f, p.maxBoostDb.coerceIn(0f, 18f))
            val targetGain = 10f.pow(targetDb / 20f)
            val attackMs = p.attackMs.coerceIn(50f, 5000f)
            val releaseMs = p.releaseMs.coerceIn(100f, 10000f)
            val attackCoeff = 1f - exp(-frameCount.toFloat() / (sampleRate * attackMs / 1000f))
            val releaseCoeff = 1f - exp(-frameCount.toFloat() / (sampleRate * releaseMs / 1000f))
            val smoothing = if (targetGain < gain) attackCoeff else releaseCoeff
            gain += (targetGain - gain) * smoothing
            if (!gain.isFinite()) gain = 1f
            gainDb = (20f * log10(gain)).coerceIn(0f, 18f)
        }
        // Per-sample ramp from the previous block's gain avoids zipper steps at block boundaries.
        val step = (gain - startGain) / frameCount
        var g = startGain
        i = 0
        while (i < frameCount) {
            g += step
            left[i] = finite(left[i] * g)
            if (channelCount > 1) right[i] = finite(right[i] * g)
            i++
        }
    }

    private fun finite(value: Float) = if (value.isFinite()) value else 0f
}

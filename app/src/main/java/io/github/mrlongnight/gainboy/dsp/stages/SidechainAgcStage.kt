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
    private var wasEnabled = false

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
        wasEnabled = false
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val p = settings.sidechainAgc
        if (!p.enabled) {
            if (wasEnabled) reset()
            return
        }
        wasEnabled = true
        if (frameCount <= 0) return
        val hp = finiteOr(p.sidechainHpfHz, DEFAULT_SIDECHAIN_HPF_HZ).coerceIn(30f, sampleRate * 0.4f)
        val targetLufs = finiteOr(p.targetLufs, DEFAULT_TARGET_LUFS).coerceIn(-24f, -6f)
        val targetRmsDb = finiteOr(p.targetRmsDb, DEFAULT_TARGET_RMS_DB).coerceIn(-36f, -6f)
        val maxBoostDb = finiteOr(p.maxBoostDb, DEFAULT_MAX_BOOST_DB).coerceIn(0f, 18f)
        val freezeThresholdDb = finiteOr(p.freezeThresholdDb, DEFAULT_FREEZE_THRESHOLD_DB).coerceIn(-72f, -24f)
        val attackMs = finiteOr(p.attackMs, DEFAULT_ATTACK_MS).coerceIn(50f, 3000f)
        val releaseMs = finiteOr(p.releaseMs, DEFAULT_RELEASE_MS).coerceIn(100f, 8000f)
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
        if (levelDb.isFinite() && levelDb >= freezeThresholdDb) {
            val targetLevelDb = (targetRmsDb + targetLufs - 3f) * 0.5f
            val targetDb = (targetLevelDb - levelDb).coerceIn(0f, maxBoostDb)
            val targetGain = 10f.pow(targetDb / 20f)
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
    private fun finiteOr(value: Float, fallback: Float) = if (value.isFinite()) value else fallback

    private companion object {
        const val DEFAULT_TARGET_LUFS = -16f
        const val DEFAULT_TARGET_RMS_DB = -18f
        const val DEFAULT_SIDECHAIN_HPF_HZ = 150f
        const val DEFAULT_MAX_BOOST_DB = 6f
        const val DEFAULT_ATTACK_MS = 500f
        const val DEFAULT_RELEASE_MS = 2500f
        const val DEFAULT_FREEZE_THRESHOLD_DB = -55f
    }
}

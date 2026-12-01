package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow

/**
 * Stereo-linked full-band RMS leveler. It changes amplitude only: no EQ, compression curve,
 * saturation, or channel-dependent processing. Detector and gain smoothing avoid pumping.
 *
 * A sudden drop of at least 8 dB relative to the recent programme level is treated as a DJ break:
 * the current gain is held and still applied, so the break stays quieter instead of being normalized.
 */
class AutoLevelStage : DspStage {
    private var sampleRate = 48_000
    private var channelCount = 2
    private var envelopePower = 0.0
    private var envelopeInitialized = false
    private var gainDb = 0f
    private var wasEnabled = false

    val currentGainDb: Float
        get() = gainDb

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8_000)
        this.channelCount = channelCount.coerceIn(1, 2)
        reset()
    }

    override fun reset() {
        envelopePower = 0.0
        envelopeInitialized = false
        gainDb = 0f
        wasEnabled = false
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        if (frameCount <= 0) return
        val p = settings.autoLevel
        if (!p.enabled) {
            if (wasEnabled) reset()
            return
        }
        wasEnabled = true

        var sum = 0.0
        var i = 0
        while (i < frameCount) {
            val l = finite(left[i])
            val r = if (channelCount > 1) finite(right[i]) else l
            sum += l.toDouble() * l
            if (channelCount > 1) sum += r.toDouble() * r
            i++
        }
        val divisor = frameCount.toDouble() * channelCount
        val blockPower = sum / divisor
        val targetDb = finiteOr(p.targetRmsDb, DEFAULT_TARGET_RMS_DB).coerceIn(-30f, -9f)
        val maxBoostDb = finiteOr(p.maxBoostDb, DEFAULT_MAX_BOOST_DB).coerceIn(0f, 18f)
        val maxCutDb = finiteOr(p.maxCutDb, DEFAULT_MAX_CUT_DB).coerceIn(0f, 18f)
        val gateDb = finiteOr(p.gateDb, DEFAULT_GATE_DB).coerceIn(-90f, -30f)
        val gatePower = 10.0.pow(gateDb / 10.0)

        if (blockPower > gatePower) {
            val startGainDb = gainDb
            val isDjBreak = envelopeInitialized &&
                blockPower < envelopePower * BREAK_FREEZE_POWER_RATIO

            if (!isDjBreak) {
                if (!envelopeInitialized) {
                    envelopePower = blockPower
                    envelopeInitialized = true
                } else {
                    val detectorSeconds = if (blockPower > envelopePower) DETECTOR_ATTACK_SECONDS else DETECTOR_RELEASE_SECONDS
                    val detector = 1.0 - exp(-frameCount.toDouble() / (sampleRate * detectorSeconds))
                    envelopePower += (blockPower - envelopePower) * detector
                }
                val levelDb = (10.0 * log10(envelopePower.coerceAtLeast(1e-12))).toFloat()
                val requestedGainDb = (targetDb - levelDb).coerceIn(-maxCutDb, maxBoostDb)
                val gainSeconds = if (requestedGainDb < gainDb) GAIN_ATTACK_SECONDS else GAIN_RELEASE_SECONDS
                val gainSmoothing = 1f - exp(-frameCount.toFloat() / (sampleRate * gainSeconds))
                gainDb += (requestedGainDb - gainDb) * gainSmoothing
            }

            // Even while frozen, apply the held gain; only detector and gain movement are paused.
            val from = 10f.pow(startGainDb / 20f)
            val to = 10f.pow(gainDb / 20f)
            val step = (to - from) / frameCount
            var gain = from
            i = 0
            while (i < frameCount) {
                gain += step
                left[i] = finite(left[i] * gain)
                if (channelCount > 1) right[i] = finite(right[i] * gain)
                i++
            }
        }
        // Below the absolute gate, hold the previous gain and leave the signal untouched.
    }

    private fun finite(value: Float): Float = if (value.isFinite()) value else 0f
    private fun finiteOr(value: Float, fallback: Float): Float = if (value.isFinite()) value else fallback

    private companion object {
        const val DEFAULT_TARGET_RMS_DB = -15f
        const val DEFAULT_MAX_BOOST_DB = 12f
        const val DEFAULT_MAX_CUT_DB = 18f
        const val DEFAULT_GATE_DB = -56f
        const val BREAK_FREEZE_POWER_RATIO = 0.15848931924611134
        const val DETECTOR_ATTACK_SECONDS = 0.25
        const val DETECTOR_RELEASE_SECONDS = 1.2
        const val GAIN_ATTACK_SECONDS = 0.22f
        const val GAIN_RELEASE_SECONDS = 1.4f
    }
}

package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow

/**
 * Stereo-linked full-band RMS leveler. It changes amplitude only: no EQ, compression curve,
 * saturation, or channel-dependent processing. A sliding detector window feeds a slow programme
 * reference so normal DJ breaks do not cause short-term gain boosts.
 */
class AutoLevelStage : DspStage {
    private var sampleRate = 48_000
    private var channelCount = 2
    private var rmsWindowPower = FloatArray(0)
    private var rmsWindowWriteIndex = 0
    private var rmsWindowFrameCount = 0
    private var rmsWindowPowerSum = 0.0
    private var holdFrames = 96_000L
    private var envelopePower = 0.0
    private var envelopeInitialized = false
    private var gainDb = 0f
    private var lowProgrammeFrames = 0L
    private var recoveryHoldFrames = 0L
    private var wasBelowProgrammeThreshold = false
    private var wasEnabled = false

    val currentGainDb: Float
        get() = gainDb

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8_000)
        this.channelCount = channelCount.coerceIn(1, 2)
        val windowFrames = (this.sampleRate * RMS_WINDOW_SECONDS).toInt().coerceAtLeast(1)
        if (rmsWindowPower.size != windowFrames) rmsWindowPower = FloatArray(windowFrames)
        holdFrames = (this.sampleRate * HOLD_SECONDS).toLong().coerceAtLeast(1L)
        reset()
    }

    override fun reset() {
        rmsWindowWriteIndex = 0
        rmsWindowFrameCount = 0
        rmsWindowPowerSum = 0.0
        envelopePower = 0.0
        envelopeInitialized = false
        gainDb = 0f
        lowProgrammeFrames = 0L
        recoveryHoldFrames = 0L
        wasBelowProgrammeThreshold = false
        wasEnabled = false
    }

    /** Clears short-term seek history while preserving the programme envelope and applied gain. */
    fun flushForSeek() {
        rmsWindowPower.fill(0f)
        rmsWindowWriteIndex = 0
        rmsWindowFrameCount = 0
        rmsWindowPowerSum = 0.0
        lowProgrammeFrames = 0L
        recoveryHoldFrames = 0L
        wasBelowProgrammeThreshold = false
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        if (frameCount <= 0) return
        val p = settings.autoLevel
        if (!p.enabled) {
            if (wasEnabled) reset()
            return
        }
        wasEnabled = true

        var blockPowerSum = 0.0
        var i = 0
        while (i < frameCount) {
            val l = finite(left[i])
            val r = if (channelCount > 1) finite(right[i]) else l
            val leftPower = l.toDouble() * l
            val rightPower = if (channelCount > 1) r.toDouble() * r else 0.0
            val framePower = (leftPower + rightPower) / channelCount
            blockPowerSum += framePower
            val previousPower = if (rmsWindowFrameCount == rmsWindowPower.size) {
                rmsWindowPower[rmsWindowWriteIndex]
            } else {
                0f
            }
            val storedPower = framePower.toFloat()
            rmsWindowPower[rmsWindowWriteIndex] = storedPower
            rmsWindowPowerSum += storedPower - previousPower
            if (rmsWindowFrameCount < rmsWindowPower.size) rmsWindowFrameCount++
            rmsWindowWriteIndex++
            if (rmsWindowWriteIndex == rmsWindowPower.size) rmsWindowWriteIndex = 0
            i++
        }

        val blockPower = blockPowerSum / frameCount
        val detectorPower = (rmsWindowPowerSum / rmsWindowFrameCount).coerceAtLeast(0.0)
        val targetDb = finiteOr(p.targetRmsDb, DEFAULT_TARGET_RMS_DB).coerceIn(-30f, -9f)
        val maxBoostDb = finiteOr(p.maxBoostDb, DEFAULT_MAX_BOOST_DB).coerceIn(0f, 18f)
        val maxCutDb = finiteOr(p.maxCutDb, DEFAULT_MAX_CUT_DB).coerceIn(0f, 18f)
        val gateDb = finiteOr(p.gateDb, DEFAULT_GATE_DB).coerceIn(MIN_GATE_DB, -30f)
        val gatePower = 10.0.pow(gateDb / 10.0)

        // Keep near-silence and isolated low-level noise out of the gain controller entirely.
        if (blockPower <= gatePower || detectorPower <= gatePower) {
            val heldGain = 10f.pow(gainDb / 20f)
            i = 0
            while (i < frameCount) {
                left[i] = finite(left[i] * heldGain)
                if (channelCount > 1) right[i] = finite(right[i] * heldGain)
                i++
            }
            return
        }

        val belowProgrammeThreshold = envelopeInitialized &&
            detectorPower < envelopePower * BREAK_FREEZE_POWER_RATIO
        if (belowProgrammeThreshold) {
            lowProgrammeFrames += frameCount.toLong()
            recoveryHoldFrames = 0L
        } else {
            if (wasBelowProgrammeThreshold) recoveryHoldFrames = holdFrames
            lowProgrammeFrames = 0L
            if (recoveryHoldFrames > 0L) {
                recoveryHoldFrames = (recoveryHoldFrames - frameCount).coerceAtLeast(0L)
            }
        }
        wasBelowProgrammeThreshold = belowProgrammeThreshold

        val holdActive = (belowProgrammeThreshold && lowProgrammeFrames < holdFrames) ||
            (!belowProgrammeThreshold && recoveryHoldFrames > 0L)
        val startGainDb = gainDb
        if (!holdActive) {
            if (!envelopeInitialized) {
                envelopePower = detectorPower
                envelopeInitialized = true
            } else {
                val detectorSeconds = if (detectorPower > envelopePower) {
                    DETECTOR_ATTACK_SECONDS
                } else {
                    DETECTOR_RELEASE_SECONDS
                }
                val detector = 1.0 - exp(-frameCount.toDouble() / (sampleRate * detectorSeconds))
                envelopePower += (detectorPower - envelopePower) * detector
            }
            val levelDb = (10.0 * log10(envelopePower.coerceAtLeast(1e-12))).toFloat()
            val requestedGainDb = (targetDb - levelDb).coerceIn(-maxCutDb, maxBoostDb)
            val gainSeconds = if (requestedGainDb < gainDb) GAIN_ATTACK_SECONDS else GAIN_RELEASE_SECONDS
            val gainSmoothing = 1f - exp(-frameCount.toFloat() / (sampleRate * gainSeconds))
            gainDb += (requestedGainDb - gainDb) * gainSmoothing
        }

        // Apply the held gain during breaks and recovery; only the controller movement is paused.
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

    private fun finite(value: Float): Float = if (value.isFinite()) value else 0f
    private fun finiteOr(value: Float, fallback: Float): Float = if (value.isFinite()) value else fallback

    private companion object {
        const val DEFAULT_TARGET_RMS_DB = -15f
        const val DEFAULT_MAX_BOOST_DB = 12f
        const val DEFAULT_MAX_CUT_DB = 18f
        const val DEFAULT_GATE_DB = -40f
        const val MIN_GATE_DB = -40f
        const val RMS_WINDOW_SECONDS = 0.75
        const val HOLD_SECONDS = 5.0
        const val BREAK_FREEZE_POWER_RATIO = 0.251188643150958
        const val DETECTOR_ATTACK_SECONDS = 0.25
        const val DETECTOR_RELEASE_SECONDS = 30.0
        const val GAIN_ATTACK_SECONDS = 3f
        const val GAIN_RELEASE_SECONDS = 5f
    }
}

package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.stages.LookaheadLimiterStage
import io.github.mrlongnight.gainboy.dsp.stages.MeteringTapStage
import io.github.mrlongnight.gainboy.dsp.stages.StaticEqStage
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.exp
import kotlin.math.pow

/** Single-owner audio-thread orchestrator. Publish immutable settings from any thread. */
class DspChain(initialSettings: DspSettings = DspSettings()) {
    private val settings = AtomicReference(initialSettings)
    private val staticEq = StaticEqStage()
    private val limiter = LookaheadLimiterStage()
    private val metering = MeteringTapStage()
    private var sampleRate = 48000
    private var channelCount = 2
    private var preGain = 1f
    private var outputTrim = 1f
    private var smoothing = 0.01f

    fun updateSettings(value: DspSettings) { settings.set(value) }
    fun currentSettings(): DspSettings = settings.get()
    fun setMeteringActive(active: Boolean) { metering.setMeteringEnabled(active) }
    fun readMeteringSnapshot(): MeteringTapStage.Snapshot = metering.readSnapshot()

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        staticEq.configure(this.sampleRate, this.channelCount)
        limiter.configure(this.sampleRate, this.channelCount)
        metering.configure(this.sampleRate, this.channelCount)
        preGain = 1f; outputTrim = 1f
        smoothing = (1f - exp(-128f / (this.sampleRate * 0.02f))).coerceIn(0.001f, 1f)
    }

    fun reset() {
        staticEq.reset(); limiter.reset(); metering.reset()
        preGain = 1f; outputTrim = 1f
    }

    /** Processes frameCount samples in-place. Caller must configure before first use. */
    fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int) {
        if (frameCount <= 0) return
        val p = settings.get()
        if (p.masterBypass) return
        metering.captureInput(left, right, frameCount)
        val targetPre = dbToLinear(p.preGainDb)
        preGain += (targetPre - preGain) * smoothing
        val targetTrim = dbToLinear(p.outputTrimDb)
        outputTrim += (targetTrim - outputTrim) * smoothing
        var i = 0
        while (i < frameCount) {
            left[i] = finite(left[i] * preGain)
            if (channelCount > 1) right[i] = finite(right[i] * preGain)
            i++
        }
        staticEq.processBlock(left, right, frameCount, p)
        i = 0
        while (i < frameCount) {
            left[i] = finite(left[i] * outputTrim)
            if (channelCount > 1) right[i] = finite(right[i] * outputTrim)
            i++
        }
        limiter.processBlock(left, right, frameCount, p)
        metering.setLimiterGainReductionDb(limiter.gainReductionDb)
        metering.processBlock(left, right, frameCount, p)
    }

    private fun dbToLinear(db: Float) = 10f.pow((if (db.isFinite()) db else 0f).coerceIn(-48f, 24f) / 20f)
    private fun finite(v: Float) = if (v.isFinite()) v else 0f
}

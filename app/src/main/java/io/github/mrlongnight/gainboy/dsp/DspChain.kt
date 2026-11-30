package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.dsp.stages.DynamicBalancerStage
import io.github.mrlongnight.gainboy.dsp.stages.LookaheadLimiterStage
import io.github.mrlongnight.gainboy.dsp.stages.MeteringTapStage
import io.github.mrlongnight.gainboy.dsp.stages.SidechainAgcStage
import io.github.mrlongnight.gainboy.dsp.stages.StaticEqStage
import java.util.Collections
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.exp
import kotlin.math.pow

/** Single-owner audio-thread orchestrator. Publish immutable settings from any thread. */
class DspChain(initialSettings: DspSettings = DspSettings()) {
    private val settings = AtomicReference(freezeSettings(initialSettings))
    private val staticEq = StaticEqStage()
    private val balancer = DynamicBalancerStage()
    private val agc = SidechainAgcStage()
    private val limiter = LookaheadLimiterStage()
    private val metering = MeteringTapStage()
    private var channelCount = 2
    private var sampleRate = 48000
    private var preGain = 1f
    private var outputTrim = 1f
    private var bypassed = false
    /** Snapshot used by the last audio block; EOS padding must use the same DSP configuration. */
    private var lastProcessedSettings = settings.get()

    /** Exact number of delayed frames held by the limiter after the most recently processed audio block. */
    val lookaheadLatencySamples: Int
        get() = limiter.pendingDrainSamples

    /** Latency added by the lookahead limiter for the currently published settings; zero while it is inactive. */
    val lookaheadLatencyUs: Long
        get() {
            val p = settings.get()
            return if (p.masterBypass || !p.limiter.enabled) 0L else limiter.latencyUsFor(p.limiter.lookaheadMs)
        }

    fun updateSettings(value: DspSettings) { settings.set(freezeSettings(value)) }
    fun currentSettings(): DspSettings = settings.get()
    fun setMeteringActive(active: Boolean) { metering.setMeteringEnabled(active) }
    fun readMeteringSnapshot(): MeteringTapStage.Snapshot = metering.readSnapshot()
    fun copyMeteringSnapshotTo(destination: DspMeteringSnapshot) = metering.copySnapshotTo(destination)

    fun configure(sampleRate: Int, channelCount: Int) {
        val rate = sampleRate.coerceAtLeast(8000)
        this.sampleRate = rate
        this.channelCount = channelCount.coerceIn(1, 2)
        staticEq.configure(rate, this.channelCount)
        balancer.configure(rate, this.channelCount)
        agc.configure(rate, this.channelCount)
        limiter.configure(rate, this.channelCount)
        metering.configure(rate, this.channelCount)
        preGain = 1f; outputTrim = 1f
        bypassed = false
    }

    fun reset() {
        resetStages()
        metering.reset()
    }

    /** Processes frameCount samples in-place. Caller must configure before first use. */
    fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int) {
        if (frameCount <= 0) return
        processBlockWithSettings(left, right, frameCount, settings.get())
    }

    /**
     * Processes zero padding with the same settings snapshot as the final real audio block.
     * This keeps the limiter's ring-buffer read offset consistent if the UI publishes a late change.
     */
    fun processEndOfStreamPadding(left: FloatArray, right: FloatArray, frameCount: Int) {
        if (frameCount <= 0) return
        processBlockWithSettings(left, right, frameCount, lastProcessedSettings)
    }

    private fun processBlockWithSettings(
        left: FloatArray,
        right: FloatArray,
        frameCount: Int,
        p: DspSettings
    ) {
        lastProcessedSettings = p
        if (p.masterBypass) {
            // Bit-identical pass-through. Clear DSP memory once, but keep the input/output meters live.
            if (!bypassed) { resetStages(); bypassed = true }
            metering.captureInput(left, right, frameCount)
            metering.setLimiterGainReductionDb(0f)
            metering.setAgcGainDb(0f)
            metering.setBalancerTelemetry(balancer.gainsDb, balancer.bandKillFreeze, balancer.breakFreeze)
            metering.processBlock(left, right, frameCount, p)
            return
        }
        bypassed = false
        metering.captureInput(left, right, frameCount)
        val smoothing = 1f - exp(-frameCount.toFloat() / (sampleRate * GAIN_SMOOTHING_SECONDS))
        val startPre = preGain
        preGain += (dbToLinear(p.preGainDb) - preGain) * smoothing
        applyGainRamp(left, right, frameCount, startPre, preGain)
        staticEq.processBlock(left, right, frameCount, p)
        balancer.processBlock(left, right, frameCount, p)
        agc.processBlock(left, right, frameCount, p)
        val startTrim = outputTrim
        outputTrim += (dbToLinear(p.outputTrimDb) - outputTrim) * smoothing
        applyGainRamp(left, right, frameCount, startTrim, outputTrim)
        limiter.processBlock(left, right, frameCount, p)
        metering.setLimiterGainReductionDb(limiter.gainReductionDb)
        metering.setAgcGainDb(agc.currentGainDb)
        metering.setBalancerTelemetry(balancer.gainsDb, balancer.bandKillFreeze, balancer.breakFreeze)
        metering.processBlock(left, right, frameCount, p)
    }

    private fun resetStages() {
        staticEq.reset(); balancer.reset(); agc.reset(); limiter.reset()
        preGain = 1f; outputTrim = 1f
    }

    /** Linear per-sample ramp so block-rate gain changes never produce zipper steps. */
    private fun applyGainRamp(left: FloatArray, right: FloatArray, frameCount: Int, from: Float, to: Float) {
        val step = (to - from) / frameCount
        var g = from
        var i = 0
        while (i < frameCount) {
            g += step
            left[i] = finite(left[i] * g)
            if (channelCount > 1) right[i] = finite(right[i] * g)
            i++
        }
    }

    private fun dbToLinear(db: Float) = 10f.pow((if (db.isFinite()) db else 0f).coerceIn(-48f, 24f) / 20f)
    private fun finite(v: Float) = if (v.isFinite()) v else 0f

    private companion object {
        const val GAIN_SMOOTHING_SECONDS = 0.02f
    }
}


/**
 * Freeze collection-backed settings before publishing them across threads. Kotlin's List is
 * read-only at the type level only; callers can still pass a mutable implementation and mutate
 * it after the atomic handoff. These copies are intentionally made on the control thread.
 */
private fun freezeSettings(value: DspSettings): DspSettings {
    val eqBands = Collections.unmodifiableList(ArrayList(value.staticEq.bands))
    val targetCurve = Collections.unmodifiableList(ArrayList(value.dynamicBalancer.targetDb))
    return value.copy(
        staticEq = value.staticEq.copy(bands = eqBands),
        dynamicBalancer = value.dynamicBalancer.copy(targetDb = targetCurve)
    )
}

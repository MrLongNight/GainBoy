package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.freezeForHandoff
import io.github.mrlongnight.gainboy.dsp.stages.LookaheadLimiterStage
import io.github.mrlongnight.gainboy.dsp.stages.MeteringTapStage
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.exp
import kotlin.math.pow

/** Single-owner audio-thread orchestrator. Publish immutable settings from any thread. */
class DspChain(initialSettings: DspSettings = DspSettings()) {
    private val settings = AtomicReference(initialSettings.freezeForHandoff())
    private val configurationLock = Any()
    private val limiter = LookaheadLimiterStage()
    private val metering = MeteringTapStage()
    @Volatile private var sampleRate = 48_000
    @Volatile private var channelCount = 2
    private var preGain = 1f
    private var automaticTrimGain = 1f
    private var outputTrim = 1f
    /** Snapshot used by the last audio block; EOS padding must use the same DSP configuration. */
    private var lastProcessedSettings = settings.get()

    /** Exact number of delayed frames held by the limiter after the most recently processed audio block. */
    val lookaheadLatencySamples: Int
        get() = limiter.pendingDrainSamples

    /** Latency added by the lookahead limiter for the currently published settings; zero while it is inactive. */
    val lookaheadLatencyUs: Long
        get() {
            val current = settings.get()
            return if (!current.limiter.enabled) 0L else limiter.latencyUsFor(current.limiter.lookaheadMs)
        }

    /** Settings are sanitized before their immutable snapshot is atomically published. */
    fun updateSettings(value: DspSettings) {
        settings.set(value.freezeForHandoff())
    }

    fun currentSettings(): DspSettings = settings.get()
    fun setMeteringActive(active: Boolean) = metering.setMeteringEnabled(active)
    fun readMeteringSnapshot(): MeteringTapStage.Snapshot = metering.readSnapshot()
    fun copyMeteringSnapshotTo(destination: DspMeteringSnapshot) = metering.copySnapshotTo(destination)

    /** Format configuration is outside processBlock(); limiter and meter buffers are prepared here. */
    fun configure(sampleRate: Int, channelCount: Int) {
        synchronized(configurationLock) {
            resetStages()
            this.sampleRate = sampleRate.coerceAtLeast(8_000)
            this.channelCount = channelCount.coerceIn(1, 2)
            limiter.configure(this.sampleRate, this.channelCount)
            metering.configure(this.sampleRate, this.channelCount)
            preGain = 1f
            automaticTrimGain = 1f
            outputTrim = 1f
        }
    }

    fun reset() = synchronized(configurationLock) {
        resetStages()
        metering.reset()
    }

    /** Clears seek-sensitive limiter and meter state without reallocating audio buffers. */
    fun flushForSeek() = synchronized(configurationLock) {
        limiter.reset()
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
        current: DspSettings
    ) {
        lastProcessedSettings = current
        metering.captureInput(left, right, frameCount)
        val smoothing = 1f - exp(-frameCount.toFloat() / (sampleRate * GAIN_SMOOTHING_SECONDS))
        val startPreGain = preGain
        preGain += (dbToLinear(current.preGainDb) - preGain) * smoothing
        val trimSmoothing = 1f - exp(
            -frameCount.toFloat() / (sampleRate * AUTOMATIC_TRIM_SMOOTHING_SECONDS)
        )
        val startAutomaticTrimGain = automaticTrimGain
        automaticTrimGain += (dbToLinear(current.automaticTrimDb) - automaticTrimGain) * trimSmoothing
        val minimumCombinedGain = dbToLinear(MIN_TOTAL_PRE_GAIN_DB)
        val maximumCombinedGain = dbToLinear(MAX_TOTAL_PRE_GAIN_DB)
        val startCombinedGain = (startPreGain * startAutomaticTrimGain)
            .coerceIn(minimumCombinedGain, maximumCombinedGain)
        val targetCombinedGain = (preGain * automaticTrimGain)
            .coerceIn(minimumCombinedGain, maximumCombinedGain)
        applyGainRamp(left, right, frameCount, startCombinedGain, targetCombinedGain)

        val startTrim = outputTrim
        outputTrim += (dbToLinear(current.outputTrimDb) - outputTrim) * smoothing
        applyGainRamp(left, right, frameCount, startTrim, outputTrim)
        limiter.processBlock(left, right, frameCount, current)

        metering.setLimiterGainReductionDb(limiter.gainReductionDb)
        metering.setAgcGainDb(current.automaticTrimDb)
        metering.processBlock(left, right, frameCount, current)
    }

    private fun resetStages() {
        limiter.reset()
        preGain = 1f
        automaticTrimGain = 1f
        outputTrim = 1f
    }

    /** Linear per-sample ramp so block-rate gain changes never produce zipper steps. */
    private fun applyGainRamp(left: FloatArray, right: FloatArray, frameCount: Int, from: Float, to: Float) {
        val step = (to - from) / frameCount
        var gain = from
        var index = 0
        while (index < frameCount) {
            left[index] = finite(left[index] * gain)
            if (channelCount > 1) right[index] = finite(right[index] * gain)
            gain += step
            index++
        }
    }

    private fun dbToLinear(db: Float) =
        10f.pow((if (db.isFinite()) db else 0f).coerceIn(-48f, 24f) / 20f)

    private fun finite(value: Float) = if (value.isFinite()) value else 0f

    private companion object {
        const val GAIN_SMOOTHING_SECONDS = 0.02f
        const val AUTOMATIC_TRIM_SMOOTHING_SECONDS = 0.3f
        const val MIN_TOTAL_PRE_GAIN_DB = -12f
        const val MAX_TOTAL_PRE_GAIN_DB = 18f
    }
}

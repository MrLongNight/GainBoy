package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.math.FftEngine
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.log10

/** Reusable meter snapshots; arrays and FFT work buffers are allocated outside the audio callback. */
class MeteringTapStage : DspStage {
    class Snapshot(displayFftBins: Int) : DspMetering {
        override val fftBins = FloatArray(displayFftBins)
        override val balancerGainsDb = FloatArray(5)
        override val bandKillFreeze = BooleanArray(5)
        override var breakFreeze = false
        override var agcGainDb = 0f
        override var inputPeakL = 0f; override var inputPeakR = 0f
        override var outputPeakL = 0f; override var outputPeakR = 0f
        override var inputRmsL = 0f; override var inputRmsR = 0f
        override var outputRmsL = 0f; override var outputRmsR = 0f
        override var shortTermLufs = -120f
        override var limiterGainReductionDb = 0f
    }

    private val fft = FftEngine(64)
    private val first = Snapshot(64)
    private val second = Snapshot(64)
    private val published = AtomicReference(first)
    private var writeTarget = second
    @Volatile private var enabled = true
    private val meteringEpoch = AtomicLong(0L)
    private var appliedMeteringEpoch = 0L
    @Volatile private var publicationVersion = 0L
    private var channelCount = 2
    private var sampleRate = 48000
    private var shortTermPower = 0.0
    private var shortTermInitialized = false
    private var inputPeakL = 0f; private var inputPeakR = 0f
    private var inputSumL = 0.0; private var inputSumR = 0.0
    private var inputFrames = 0
    private val stereoRmsEvents = StereoRmsEvents
    private var stereoRmsWindowSumL = 0.0
    private var stereoRmsWindowSumR = 0.0
    private var stereoRmsWindowPeakL = 0f
    private var stereoRmsWindowPeakR = 0f
    private var stereoRmsWindowFrames = 0
    private var limiterGrDb = 0f
    private var agcGain = 0f
    private var balancerGains: FloatArray? = null
    private var balancerFreeze: BooleanArray? = null
    private var breakIsFrozen = false

    fun setMeteringEnabled(active: Boolean) {
        val wasEnabled = enabled
        enabled = active
        if (!wasEnabled && active) meteringEpoch.incrementAndGet()
    }
    fun setLimiterGainReductionDb(value: Float) { limiterGrDb = if (value.isFinite()) value.coerceAtLeast(0f) else 0f }
    fun setAgcGainDb(value: Float) { agcGain = if (value.isFinite()) value else 0f }
    fun setBalancerTelemetry(gains: FloatArray, freeze: BooleanArray, breakFreeze: Boolean) {
        balancerGains = gains; balancerFreeze = freeze; breakIsFrozen = breakFreeze
    }
    /** Borrowed engine snapshot; use copySnapshotTo() when a consumer retains data between calls. */
    fun readSnapshot(): Snapshot = published.get()

    /** Seqlock copy into caller-owned storage; never allocates and never exposes a buffer being written. */
    fun copySnapshotTo(destination: DspMeteringSnapshot) {
        while (true) {
            val before = publicationVersion
            if (before and 1L != 0L) continue
            destination.copyFrom(published.get())
            val after = publicationVersion
            if (before == after) return
        }
    }

    fun captureInput(left: FloatArray, right: FloatArray, frameCount: Int) {
        if (!enabled) return
        beginMeteringIfNeeded()
        val stereo = channelCount > 1
        var i = 0
        while (i < frameCount) {
            val l = abs(finite(left[i])); val r = if (stereo) abs(finite(right[i])) else l
            if (l > inputPeakL) inputPeakL = l
            if (r > inputPeakR) inputPeakR = r
            inputSumL += l.toDouble() * l; inputSumR += r.toDouble() * r
            i++
        }
        inputFrames += frameCount
    }

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        fft.configure(this.sampleRate)
        reset()
    }
    override fun reset() {
        publicationVersion++
        try {
            clearSnapshot(first)
            clearSnapshot(second)
            published.set(first)
            writeTarget = second
        } finally {
            publicationVersion++
        }
        inputPeakL = 0f; inputPeakR = 0f; inputSumL = 0.0; inputSumR = 0.0; inputFrames = 0
        stereoRmsWindowSumL = 0.0; stereoRmsWindowSumR = 0.0; stereoRmsWindowFrames = 0
        stereoRmsWindowPeakL = 0f; stereoRmsWindowPeakR = 0f
        shortTermPower = 0.0; shortTermInitialized = false
        limiterGrDb = 0f
        agcGain = 0f
        balancerGains?.fill(0f)
        balancerFreeze?.fill(false)
        balancerGains = null
        balancerFreeze = null
        breakIsFrozen = false
        appliedMeteringEpoch = meteringEpoch.get()
        fft.reset()
        stereoRmsEvents.reset()
    }

    private fun clearSnapshot(snapshot: Snapshot) {
        snapshot.fftBins.fill(0f)
        snapshot.balancerGainsDb.fill(0f)
        snapshot.bandKillFreeze.fill(false)
        snapshot.breakFreeze = false
        snapshot.agcGainDb = 0f
        snapshot.inputPeakL = 0f
        snapshot.inputPeakR = 0f
        snapshot.outputPeakL = 0f
        snapshot.outputPeakR = 0f
        snapshot.inputRmsL = 0f
        snapshot.inputRmsR = 0f
        snapshot.outputRmsL = 0f
        snapshot.outputRmsR = 0f
        snapshot.shortTermLufs = -120f
        snapshot.limiterGainReductionDb = 0f
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        if (!enabled) return
        if (frameCount <= 0) return
        beginMeteringIfNeeded()
        publicationVersion++
        try {
            fft.processBlock(left, right, frameCount, channelCount)
            val target = writeTarget
            val stereo = channelCount > 1
            var peakL = 0f; var peakR = 0f
            var sumL = 0.0; var sumR = 0.0
            var i = 0
            while (i < frameCount) {
                val l = abs(finite(left[i])); val r = if (stereo) abs(finite(right[i])) else l
                if (l > peakL) peakL = l
                if (r > peakR) peakR = r
                sumL += l.toDouble() * l; sumR += r.toDouble() * r
                i++
            }
            target.inputPeakL = inputPeakL; target.inputPeakR = inputPeakR
            target.outputPeakL = peakL; target.outputPeakR = peakR
            target.inputRmsL = if (inputFrames > 0) sqrt(inputSumL / inputFrames).toFloat() else 0f
            target.inputRmsR = if (inputFrames > 0) sqrt(inputSumR / inputFrames).toFloat() else 0f
            target.outputRmsL = sqrt(sumL / frameCount).toFloat()
            target.outputRmsR = sqrt(sumR / frameCount).toFloat()
            publishStereoRms(sumL, sumR, peakL, peakR, frameCount)
            val blockPower = (sumL + sumR) / (2.0 * frameCount)
            val smoothing = 1.0 - exp(-frameCount.toDouble() / (sampleRate * SHORT_TERM_SECONDS))
            if (!shortTermInitialized) {
                shortTermPower = blockPower
                shortTermInitialized = true
            } else {
                shortTermPower += (blockPower - shortTermPower) * smoothing
            }
            val shortTermRms = sqrt(shortTermPower.coerceAtLeast(1e-12))
            target.shortTermLufs = (20.0 * log10(shortTermRms) - 0.691).toFloat()
            target.limiterGainReductionDb = limiterGrDb
            target.agcGainDb = agcGain
            val gains = balancerGains; val freezes = balancerFreeze
            i = 0
            while (i < 5) {
                target.balancerGainsDb[i] = gains?.get(i) ?: 0f
                target.bandKillFreeze[i] = freezes?.get(i) ?: false
                i++
            }
            target.breakFreeze = breakIsFrozen
            i = 0
            while (i < target.fftBins.size) { target.fftBins[i] = fft.displayBins[i]; i++ }
            published.set(target)
            writeTarget = if (target === first) second else first
            inputPeakL = 0f; inputPeakR = 0f; inputSumL = 0.0; inputSumR = 0.0; inputFrames = 0
        } finally {
            publicationVersion++
        }
    }

    /** Called only by the audio thread; prevents stale peaks/FFT history after foreground metering resumes. */
    private fun beginMeteringIfNeeded() {
        val epoch = meteringEpoch.get()
        if (epoch == appliedMeteringEpoch) return
        inputPeakL = 0f; inputPeakR = 0f
        inputSumL = 0.0; inputSumR = 0.0; inputFrames = 0
        stereoRmsWindowSumL = 0.0; stereoRmsWindowSumR = 0.0; stereoRmsWindowFrames = 0
        stereoRmsWindowPeakL = 0f; stereoRmsWindowPeakR = 0f
        shortTermPower = 0.0; shortTermInitialized = false
        fft.reset()
        appliedMeteringEpoch = epoch
    }

    /** Publishes RMS/peak telemetry through atomic scalar storage every 25 ms of audio. */
    private fun publishStereoRms(
        sumL: Double,
        sumR: Double,
        peakL: Float,
        peakR: Float,
        frameCount: Int
    ) {
        stereoRmsWindowSumL += sumL
        stereoRmsWindowSumR += sumR
        if (peakL > stereoRmsWindowPeakL) stereoRmsWindowPeakL = peakL
        if (peakR > stereoRmsWindowPeakR) stereoRmsWindowPeakR = peakR
        stereoRmsWindowFrames += frameCount
        val framesPerEvent = (sampleRate.toLong() * StereoRmsEvents.INTERVAL_MILLIS / 1000L).toInt().coerceAtLeast(1)
        if (stereoRmsWindowFrames < framesPerEvent) return

        val frames = stereoRmsWindowFrames
        stereoRmsEvents.publish(
            sqrt(stereoRmsWindowSumL / frames).toFloat(),
            sqrt(stereoRmsWindowSumR / frames).toFloat(),
            stereoRmsWindowPeakL,
            stereoRmsWindowPeakR
        )
        stereoRmsWindowSumL = 0.0
        stereoRmsWindowSumR = 0.0
        stereoRmsWindowPeakL = 0f
        stereoRmsWindowPeakR = 0f
        stereoRmsWindowFrames = 0
    }

    private fun finite(v: Float) = if (v.isFinite()) v else 0f

    private companion object {
        const val SHORT_TERM_SECONDS = 3.0
    }
}

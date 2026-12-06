package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow

/**
 * Stereo-linked lookahead limiter. The gain target is the minimum required gain over the whole lookahead
 * window (monotonic deque, no allocation), so a transient keeps its reduction until it has left the delay line.
 * Attacks use a bounded slew that always completes within half the lookahead; a final hard ceiling guard
 * catches any residue.
 */
class LookaheadLimiterStage : DspStage {
    private var delayL = FloatArray(2)
    private var delayR = FloatArray(2)
    private var holdIndex = LongArray(2)
    private var holdValue = FloatArray(2)
    private var peakHistoryL = FloatArray(4)
    private var peakHistoryR = FloatArray(4)
    private var peakHistoryWrite = 0
    private var mask = 1
    private var write = 0
    private var holdHead = 0
    private var holdTail = 0
    private var sampleCounter = 0L
    private var sampleRate = 48000
    private var channelCount = 2
    private var gain = 1f
    private var ceiling = 0.8912509f
    private var drive = 1f
    private var release = 0.01f
    private var lookaheadSamples = 1
    /** Exact active delay length from the most recently processed audio block. */
    var pendingDrainSamples: Int = 0
        private set
    private var dirty = false
    var gainReductionDb: Float = 0f
        private set
    /** Latency of the last processed block in microseconds; zero while the limiter is disabled. */
    var lookaheadLatencyUs: Long = 0L
        private set

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        val size = nextPowerOfTwo((this.sampleRate / 10) + 2)
        delayL = FloatArray(size)
        delayR = FloatArray(size)
        holdIndex = LongArray(size)
        holdValue = FloatArray(size)
        peakHistoryL = FloatArray(4)
        peakHistoryR = FloatArray(4)
        mask = size - 1
        reset()
    }

    override fun reset() {
        delayL.fill(0f); delayR.fill(0f)
        peakHistoryL.fill(0f); peakHistoryR.fill(0f)
        peakHistoryWrite = 0
        write = 0; holdHead = 0; holdTail = 0; sampleCounter = 0L
        gain = 1f; gainReductionDb = 0f; dirty = false
        pendingDrainSamples = 0
        lookaheadLatencyUs = 0L
    }

    /** Effective lookahead in samples for a setting, clamped to the preallocated delay line. */
    fun lookaheadSamplesFor(lookaheadMs: Float): Int {
        val safeLookaheadMs = finiteOr(lookaheadMs, DEFAULT_LOOKAHEAD_MS).coerceIn(0f, 10f)
        return (sampleRate * safeLookaheadMs / 1000f).toInt().coerceIn(1, delayL.size - 1)
    }

    fun latencyUsFor(lookaheadMs: Float): Long =
        lookaheadSamplesFor(lookaheadMs).toLong() * 1_000_000L / sampleRate

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val p = settings.limiter
        if (!p.enabled) {
            if (dirty) reset()
            lookaheadLatencyUs = 0L
            pendingDrainSamples = 0
            return
        }
        val ceilingDbtp = finiteOr(p.ceilingDbtp, DEFAULT_CEILING_DBTP).coerceIn(-12f, 0f)
        val driveDb = finiteOr(p.driveDb, DEFAULT_DRIVE_DB)
        val makeupDb = finiteOr(p.makeupDb, DEFAULT_MAKEUP_DB)
        ceiling = 10f.pow(ceilingDbtp / 20f)
        drive = 10f.pow((driveDb + makeupDb).coerceIn(-24f, 24f) / 20f)
        lookaheadSamples = lookaheadSamplesFor(p.lookaheadMs)
        pendingDrainSamples = lookaheadSamples
        lookaheadLatencyUs = lookaheadSamples.toLong() * 1_000_000L / sampleRate
        val releaseMs = finiteOr(p.releaseMs, DEFAULT_RELEASE_MS).coerceIn(5f, 2000f)
        val releaseSamples = (sampleRate * releaseMs / 1000f).coerceAtLeast(1f)
        release = 1f - exp(-1f / releaseSamples)
        val attackStep = 2f / lookaheadSamples
        var minGain = 1f
        dirty = true
        var i = 0
        while (i < frameCount) {
            val inL = finite(left[i])
            val inR = if (channelCount > 1) finite(right[i]) else inL
            peakHistoryWrite = (peakHistoryWrite + 1) and 3
            peakHistoryL[peakHistoryWrite] = inL
            peakHistoryR[peakHistoryWrite] = inR
            val samplePeak = maxOf(abs(inL), abs(inR))
            val interSamplePeak = maxOf(
                interpolatedPeak(peakHistoryL, peakHistoryWrite),
                if (channelCount > 1) interpolatedPeak(peakHistoryR, peakHistoryWrite)
                else interpolatedPeak(peakHistoryL, peakHistoryWrite)
            )
            val peak = maxOf(samplePeak, interSamplePeak) * drive
            val desired = if (peak > ceiling && peak > 0f) ceiling / peak else 1f
            while (holdTail != holdHead && holdValue[(holdTail - 1) and mask] >= desired) holdTail--
            holdIndex[holdTail and mask] = sampleCounter
            holdValue[holdTail and mask] = desired
            holdTail++
            val oldest = sampleCounter - lookaheadSamples
            while (holdIndex[holdHead and mask] < oldest) holdHead++
            val target = holdValue[holdHead and mask]
            if (target < gain) {
                gain -= attackStep
                if (gain < target) gain = target
            } else {
                gain += (target - gain) * release
            }
            if (gain < minGain) minGain = gain
            val read = (write - lookaheadSamples) and mask
            val outL = delayL[read] * gain
            val outR = delayR[read] * gain
            delayL[write] = inL * drive
            delayR[write] = inR * drive
            left[i] = finite(outL).coerceIn(-ceiling, ceiling)
            if (channelCount > 1) right[i] = finite(outR).coerceIn(-ceiling, ceiling)
            write = (write + 1) and mask
            sampleCounter++
            i++
        }
        gainReductionDb = if (minGain > 0f) (-20f * log10(minGain)).coerceAtLeast(0f) else 120f
    }

    /** Four-times cubic interpolation estimates peaks between adjacent samples without audio-path allocation. */
    private fun interpolatedPeak(history: FloatArray, newest: Int): Float {
        val x0 = history[newest]
        val x1 = history[(newest - 1) and 3]
        val x2 = history[(newest - 2) and 3]
        val x3 = history[(newest - 3) and 3]
        val q1 = abs(0.1171875f * x0 + 1.0546875f * x1 - 0.2109375f * x2 + 0.0390625f * x3)
        val q2 = abs(0.3125f * x0 + 0.9375f * x1 - 0.3125f * x2 + 0.0625f * x3)
        val q3 = abs(0.6015625f * x0 + 0.6015625f * x1 - 0.2578125f * x2 + 0.0546875f * x3)
        return maxOf(q1, q2, q3)
    }

    private fun nextPowerOfTwo(value: Int): Int {
        var n = 1
        while (n < value) n = n shl 1
        return n
    }
    private fun finite(v: Float) = if (v.isFinite()) v else 0f
    private fun finiteOr(value: Float, fallback: Float) = if (value.isFinite()) value else fallback

    private companion object {
        const val DEFAULT_CEILING_DBTP = -1f
        const val DEFAULT_DRIVE_DB = 0f
        const val DEFAULT_MAKEUP_DB = 0f
        const val DEFAULT_LOOKAHEAD_MS = 5f
        const val DEFAULT_RELEASE_MS = 80f
    }
}

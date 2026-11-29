package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** Stereo-linked lookahead limiter with a rolling peak window and smoothed release. */
class LookaheadLimiterStage : DspStage {
    private var delayL = FloatArray(2)
    private var delayR = FloatArray(2)
    private var peakRing = FloatArray(2)
    private var peakValues = FloatArray(2)
    private var peakIndices = LongArray(2)
    private var mask = 1
    private var write = 0
    private var sampleCounter = 0L
    private var peakHead = 0
    private var peakSize = 0
    private var lastLookaheadSamples = 1
    private var sampleRate = 48000
    private var channelCount = 2
    private var wasEnabled = false
    private var gain = 1f
    private var ceiling = 0.8912509f
    private var drive = 1f
    private var release = 0.01f
    private var lookaheadSamples = 1
    var gainReductionDb: Float = 0f
        private set
    val lookaheadLatencyUs: Long
        get() = lookaheadSamples.toLong() * 1_000_000L / sampleRate

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        val size = nextPowerOfTwo((this.sampleRate / 10) + 2)
        delayL = FloatArray(size)
        delayR = FloatArray(size)
        peakRing = FloatArray(size)
        peakValues = FloatArray(size)
        peakIndices = LongArray(size)
        mask = size - 1
        reset()
    }

    override fun reset() {
        delayL.fill(0f)
        delayR.fill(0f)
        peakRing.fill(0f)
        peakValues.fill(0f)
        peakIndices.fill(0L)
        write = 0
        sampleCounter = 0L
        peakHead = 0
        peakSize = 0
        lastLookaheadSamples = 1
        wasEnabled = false
        gain = 1f
        gainReductionDb = 0f
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        if (frameCount <= 0) return
        val p = settings.limiter
        if (!p.enabled) {
            if (wasEnabled) reset()
            return
        }
        if (!wasEnabled) {
            reset()
            wasEnabled = true
        }

        ceiling = 10f.pow(p.ceilingDbtp.coerceIn(-12f, 0f) / 20f)
        drive = 10f.pow((p.driveDb + p.makeupDb).coerceIn(-24f, 24f) / 20f)
        lookaheadSamples = (sampleRate * p.lookaheadMs.coerceIn(0f, 10f) / 1000f)
            .toInt().coerceIn(1, delayL.size - 1)
        val releaseSamples = (sampleRate * p.releaseMs.coerceIn(5f, 2000f) / 1000f).coerceAtLeast(1f)
        release = 1f - exp(-1f / releaseSamples)

        // Preserve the already-buffered lookahead history when the user changes its duration.
        if (lookaheadSamples != lastLookaheadSamples) rebuildPeakWindow()

        var i = 0
        while (i < frameCount) {
            val inL = finite(left[i])
            val inR = if (channelCount > 1) finite(right[i]) else inL
            val drivenL = inL * drive
            val drivenR = inR * drive
            val currentPeak = maxOf(abs(drivenL), abs(drivenR))

            peakRing[write] = currentPeak
            enqueuePeak(currentPeak, sampleCounter)
            expirePeaks(sampleCounter - lookaheadSamples)

            val windowPeak = if (peakSize > 0) peakValues[peakHead] else 0f
            val desiredGain = if (windowPeak > ceiling && windowPeak > 0f) {
                ceiling / windowPeak
            } else {
                1f
            }
            if (desiredGain < gain) gain = desiredGain
            else gain += (desiredGain - gain) * release

            val read = (write - lookaheadSamples) and mask
            val outL = delayL[read] * gain
            val outR = delayR[read] * gain
            delayL[write] = drivenL
            delayR[write] = drivenR
            left[i] = finite(outL).coerceIn(-ceiling, ceiling)
            if (channelCount > 1) right[i] = finite(outR).coerceIn(-ceiling, ceiling)

            write = (write + 1) and mask
            sampleCounter++
            i++
        }
        gainReductionDb = if (gain > 0f) (-20f * kotlin.math.log10(gain)).coerceAtLeast(0f) else 120f
    }

    /** Rebuilds the monotonic deque from the samples already stored in the peak ring. */
    private fun rebuildPeakWindow() {
        peakHead = 0
        peakSize = 0
        var age = lookaheadSamples
        while (age > 0) {
            val index = sampleCounter - age
            if (index >= 0L) {
                val slot = (write - age) and mask
                enqueuePeak(peakRing[slot], index)
            }
            age--
        }
        lastLookaheadSamples = lookaheadSamples
    }

    /** Monotonic decreasing deque; the largest peak is always at its head. */
    private fun enqueuePeak(value: Float, index: Long) {
        while (peakSize > 0) {
            val tail = (peakHead + peakSize - 1) and mask
            if (peakValues[tail] > value) break
            peakSize--
        }
        val slot = (peakHead + peakSize) and mask
        peakValues[slot] = value
        peakIndices[slot] = index
        peakSize++
    }

    private fun expirePeaks(firstValidIndex: Long) {
        while (peakSize > 0 && peakIndices[peakHead] < firstValidIndex) {
            peakHead = (peakHead + 1) and mask
            peakSize--
        }
    }

    private fun nextPowerOfTwo(value: Int): Int {
        var n = 1
        while (n < value) n = n shl 1
        return n
    }

    private fun finite(value: Float) = if (value.isFinite() && abs(value) > 1e-20f) value else 0f
}

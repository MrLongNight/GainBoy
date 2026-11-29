package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

/** Stereo-linked lookahead delay with smoothed gain and a final hard ceiling guard. */
class LookaheadLimiterStage : DspStage {
    private var delayL = FloatArray(2)
    private var delayR = FloatArray(2)
    private var mask = 1
    private var write = 0
    private var sampleRate = 48000
    private var channelCount = 2
    private var gain = 1f
    private var ceiling = 0.8912509f
    private var drive = 1f
    private var release = 0.01f
    private var lookaheadSamples = 1
    var gainReductionDb: Float = 0f
        private set

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        val size = nextPowerOfTwo((this.sampleRate / 10) + 2)
        delayL = FloatArray(size)
        delayR = FloatArray(size)
        mask = size - 1
        reset()
    }

    override fun reset() {
        delayL.fill(0f); delayR.fill(0f)
        write = 0; gain = 1f; gainReductionDb = 0f
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val p = settings.limiter
        if (!p.enabled) return
        ceiling = 10f.pow(p.ceilingDbtp.coerceIn(-12f, 0f) / 20f)
        drive = 10f.pow((p.driveDb + p.makeupDb).coerceIn(-24f, 24f) / 20f)
        lookaheadSamples = (sampleRate * p.lookaheadMs.coerceIn(0f, 10f) / 1000f).toInt().coerceIn(1, delayL.size - 1)
        val releaseSamples = (sampleRate * p.releaseMs.coerceIn(5f, 2000f) / 1000f).coerceAtLeast(1f)
        release = 1f - exp(-1f / releaseSamples)
        var i = 0
        while (i < frameCount) {
            val inL = finite(left[i])
            val inR = if (channelCount > 1) finite(right[i]) else inL
            val peak = maxOf(abs(inL), abs(inR)) * drive
            val desired = if (peak > ceiling && peak > 0f) ceiling / peak else 1f
            if (desired < gain) gain = desired else gain += (desired - gain) * release
            val read = (write - lookaheadSamples) and mask
            val outL = delayL[read] * gain
            val outR = delayR[read] * gain
            delayL[write] = inL * drive
            delayR[write] = inR * drive
            left[i] = finite(outL).coerceIn(-ceiling, ceiling)
            if (channelCount > 1) right[i] = finite(outR).coerceIn(-ceiling, ceiling)
            write = (write + 1) and mask
            i++
        }
        gainReductionDb = if (gain > 0f) (-20f * kotlin.math.log10(gain)).coerceAtLeast(0f) else 120f
    }

    private fun nextPowerOfTwo(value: Int): Int {
        var n = 1
        while (n < value) n = n shl 1
        return n
    }
    private fun finite(v: Float) = if (v.isFinite()) v else 0f
}

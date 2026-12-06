package io.github.mrlongnight.gainboy.dsp

import android.annotation.SuppressLint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tan

/** Streaming K-weighting biquad section with portable and API-33+ fused arithmetic paths. */
internal class BiquadFilter private constructor(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
    private val useFusedMultiplyAdd: Boolean
) {
    private var state1 = 0.0
    private var state2 = 0.0

    @SuppressLint("NewApi")
    fun process(input: Double): Double {
        val output: Double
        val nextState1: Double
        val nextState2: Double
        if (useFusedMultiplyAdd) {
            output = Math.fma(b0, input, state1)
            nextState1 = Math.fma(-a1, output, Math.fma(b1, input, state2))
            nextState2 = Math.fma(-a2, output, b2 * input)
        } else {
            output = b0 * input + state1
            nextState1 = b1 * input - a1 * output + state2
            nextState2 = b2 * input - a2 * output
        }
        state1 = if (abs(nextState1) < DENORMAL_LIMIT) 0.0 else nextState1
        state2 = if (abs(nextState2) < DENORMAL_LIMIT) 0.0 else nextState2
        if (output.isFinite()) return output
        state1 = 0.0
        state2 = 0.0
        return 0.0
    }

    companion object {
        fun highShelf(sampleRate: Int, useFma: Boolean): BiquadFilter {
            val k = tan(PI * HIGH_SHELF_FREQUENCY / sampleRate)
            val vh = 10.0.pow(HIGH_SHELF_GAIN_DB / 20.0)
            val vb = vh.pow(HIGH_SHELF_B)
            val a0 = 1.0 + k / HIGH_SHELF_Q + k * k
            val b0 = (vh + vb * k / HIGH_SHELF_Q + k * k) / a0
            val b1 = 2.0 * (k * k - vh) / a0
            val b2 = (vh - vb * k / HIGH_SHELF_Q + k * k) / a0
            val a1 = 2.0 * (k * k - 1.0) / a0
            val a2 = (1.0 - k / HIGH_SHELF_Q + k * k) / a0
            return BiquadFilter(b0, b1, b2, a1, a2, useFma)
        }

        fun rlbHighPass(sampleRate: Int, useFma: Boolean): BiquadFilter {
            val k = tan(PI * RLB_FREQUENCY / sampleRate)
            val a0 = 1.0 + k / RLB_Q + k * k
            val b0 = 1.0 / a0
            val b1 = -2.0 / a0
            val b2 = 1.0 / a0
            val a1 = 2.0 * (k * k - 1.0) / a0
            val a2 = (1.0 - k / RLB_Q + k * k) / a0
            return BiquadFilter(b0, b1, b2, a1, a2, useFma)
        }

        private const val DENORMAL_LIMIT = 1e-30
        private const val HIGH_SHELF_FREQUENCY = 1_681.974450955533
        private const val HIGH_SHELF_GAIN_DB = 3.999843853973347
        private const val HIGH_SHELF_Q = 0.7071752369554196
        private const val HIGH_SHELF_B = 0.4996667741545416
        private const val RLB_FREQUENCY = 38.13547087602444
        private const val RLB_Q = 0.5003270373238773
    }
}

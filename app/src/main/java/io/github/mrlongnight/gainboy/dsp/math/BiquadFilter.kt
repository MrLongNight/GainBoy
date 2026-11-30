package io.github.mrlongnight.gainboy.dsp.math

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Mutable Direct Form II Transposed biquad. Configure off the audio callback. */
class BiquadFilter {
    internal var coefficientUpdateCount: Int = 0
        private set
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var z1 = 0f
    private var z2 = 0f

    fun reset() { z1 = 0f; z2 = 0f }

    fun setCoefficients(nb0: Float, nb1: Float, nb2: Float, na0: Float, na1: Float, na2: Float) {
        if (!na0.isFinite() || kotlin.math.abs(na0) < 1e-12f) { setIdentity(); return }
        val inv = 1f / na0
        b0 = finite(nb0 * inv); b1 = finite(nb1 * inv); b2 = finite(nb2 * inv)
        a1 = finite(na1 * inv); a2 = finite(na2 * inv)
        coefficientUpdateCount++
    }

    fun setIdentity() { b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f; reset(); coefficientUpdateCount++ }

    fun process(input: Float): Float {
        val x = finite(input)
        val y = finite(b0 * x + z1)
        z1 = denormal(b1 * x - a1 * y + z2)
        z2 = denormal(b2 * x - a2 * y)
        return y
    }

    fun setLowPass(sampleRate: Int, frequencyHz: Float, q: Float = 0.70710677f) =
        setRbJ(sampleRate, frequencyHz, q, 0f, 0f, 0f, 0)

    fun setHighPass(sampleRate: Int, frequencyHz: Float, q: Float = 0.70710677f) =
        setRbJ(sampleRate, frequencyHz, q, 0f, 0f, 0f, 1)

    fun setPeaking(sampleRate: Int, frequencyHz: Float, gainDb: Float, q: Float) =
        setRbJ(sampleRate, frequencyHz, q, gainDb, 0f, 0f, 2)

    fun setLowShelf(sampleRate: Int, frequencyHz: Float, gainDb: Float, slope: Float = 1f) =
        setRbJ(sampleRate, frequencyHz, 0.70710677f, gainDb, slope, 0f, 3)

    fun setHighShelf(sampleRate: Int, frequencyHz: Float, gainDb: Float, slope: Float = 1f) =
        setRbJ(sampleRate, frequencyHz, 0.70710677f, gainDb, slope, 0f, 4)

    private fun setRbJ(sr: Int, hz: Float, qValue: Float, gain: Float, slope: Float, unused: Float, type: Int) {
        if (sr < 2 || !hz.isFinite() || hz <= 0f || hz >= sr * 0.49f) { setIdentity(); return }
        val w = (2.0 * PI * hz / sr).toFloat()
        val c = cos(w); val s = sin(w)
        val q = if (qValue.isFinite()) qValue.coerceIn(0.1f, 20f) else 0.70710677f
        val alpha = s / (2f * q)
        val safeGain = if (gain.isFinite()) gain.coerceIn(-36f, 24f) else 0f
        val a = 10.0.pow(safeGain / 40.0).toFloat()
        val a0: Float
        val aa1: Float
        val aa2: Float
        val bb0: Float
        val bb1: Float
        val bb2: Float
        when (type) {
            0 -> { bb0=(1f-c)*0.5f; bb1=1f-c; bb2=bb0; a0=1f+alpha; aa1=-2f*c; aa2=1f-alpha }
            1 -> { bb0=(1f+c)*0.5f; bb1=-(1f+c); bb2=bb0; a0=1f+alpha; aa1=-2f*c; aa2=1f-alpha }
            2 -> { bb0=1f+alpha*a; bb1=-2f*c; bb2=1f-alpha*a; a0=1f+alpha/a; aa1=-2f*c; aa2=1f-alpha/a }
            else -> {
                val requestedSlope = if (slope.isFinite()) slope.coerceIn(0.1f, 4f) else 1f
                // The RBJ shelf radicand must stay non-negative. At high boost/cut,
                // some nominal S values are outside the realizable cookbook range.
                val gainShape = a + 1f / a
                val maximumSlope = if (gainShape > 2f) 1f / (1f - 2f / gainShape) else 4f
                val safeSlope = minOf(requestedSlope, maximumSlope)
                val radicand = (gainShape * (1f / safeSlope - 1f) + 2f).coerceAtLeast(0f)
                val sh = sqrt(radicand)
                // RBJ shelf alpha is sin(w0)/2 * sh; unlike LP/HP/Q filters, it does not use Q.
                val shelfAlpha = 0.5f * s * sh
                val ap = 2f * sqrt(a) * shelfAlpha
                if (type == 3) {
                    bb0=a*((a+1f)-(a-1f)*c+ap); bb1=2f*a*((a-1f)-(a+1f)*c); bb2=a*((a+1f)-(a-1f)*c-ap)
                    a0=(a+1f)+(a-1f)*c+ap; aa1=-2f*((a-1f)+(a+1f)*c); aa2=(a+1f)+(a-1f)*c-ap
                } else {
                    bb0=a*((a+1f)+(a-1f)*c+ap); bb1=-2f*a*((a-1f)+(a+1f)*c); bb2=a*((a+1f)+(a-1f)*c-ap)
                    a0=(a+1f)-(a-1f)*c+ap; aa1=2f*((a-1f)-(a+1f)*c); aa2=(a+1f)-(a-1f)*c-ap
                }
            }
        }
        setCoefficients(bb0, bb1, bb2, a0, aa1, aa2)
    }

    private fun finite(v: Float) = if (v.isFinite()) v else 0f
    private fun denormal(v: Float) = if (kotlin.math.abs(v) < 1e-20f) 0f else finite(v)
}

/** Fourth-order Linkwitz-Riley low/high pair: two cascaded Butterworth biquads per branch. */
class LinkwitzRileyCrossover {
    private val lowA = BiquadFilter()
    private val lowB = BiquadFilter()
    private val highA = BiquadFilter()
    private val highB = BiquadFilter()

    fun configure(sampleRate: Int, frequencyHz: Float) {
        lowA.setLowPass(sampleRate, frequencyHz); lowB.setLowPass(sampleRate, frequencyHz)
        highA.setHighPass(sampleRate, frequencyHz); highB.setHighPass(sampleRate, frequencyHz)
    }

    fun reset() { lowA.reset(); lowB.reset(); highA.reset(); highB.reset() }
    fun processLow(input: Float) = lowB.process(lowA.process(input))
    fun processHigh(input: Float) = highB.process(highA.process(input))
}

package io.github.mrlongnight.gainboy.dsp.stages

import io.github.mrlongnight.gainboy.dsp.math.LinkwitzRileyCrossover
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** Five-band, stereo-linked spectral balancer with DJ break and isolated-band freezes. */
class DynamicBalancerStage : DspStage {
    private val analysisL = Array(4) { LinkwitzRileyCrossover() }
    private val analysisR = Array(4) { LinkwitzRileyCrossover() }
    private val renderL = Array(4) { LinkwitzRileyCrossover() }
    private val renderR = Array(4) { LinkwitzRileyCrossover() }
    private val bandEnergy = DoubleArray(5)
    private val levelsDb = FloatArray(5)
    private val baselineDb = FloatArray(5) { -60f }
    private val baselineReady = BooleanArray(5)
    private val gainsLinear = FloatArray(5) { 1f }
    private val prevGainsLinear = FloatArray(5) { 1f }
    private val rampCurrent = FloatArray(5) { 1f }
    private val rampStep = FloatArray(5)
    val gainsDb = FloatArray(5)
    val bandKillFreeze = BooleanArray(5)
    var breakFreeze: Boolean = false
        private set
    private var sampleRate = 48000
    private var channelCount = 2
    private var wasEnabled = false

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8000)
        this.channelCount = channelCount.coerceIn(1, 2)
        val cuts = floatArrayOf(120f, 500f, 2000f, 8000f)
        var i = 0
        while (i < 4) {
            analysisL[i].configure(this.sampleRate, cuts[i]); analysisR[i].configure(this.sampleRate, cuts[i])
            renderL[i].configure(this.sampleRate, cuts[i]); renderR[i].configure(this.sampleRate, cuts[i])
            i++
        }
        reset()
    }

    override fun reset() {
        var i = 0
        while (i < 4) {
            analysisL[i].reset(); analysisR[i].reset()
            renderL[i].reset(); renderR[i].reset()
            i++
        }
        bandEnergy.fill(0.0); baselineDb.fill(-60f); baselineReady.fill(false)
        gainsLinear.fill(1f); prevGainsLinear.fill(1f); gainsDb.fill(0f); bandKillFreeze.fill(false); breakFreeze = false
        wasEnabled = false
    }

    override fun processBlock(left: FloatArray, right: FloatArray, frameCount: Int, settings: DspSettings) {
        val p = settings.dynamicBalancer
        if (!p.enabled) {
            if (wasEnabled) reset()
            return
        }
        wasEnabled = true
        if (frameCount <= 0) return
        bandEnergy.fill(0.0)
        var i = 0
        while (i < frameCount) {
            var l = finite(left[i]); var r = if (channelCount > 1) finite(right[i]) else l
            var split = 0
            while (split < 4) {
                val lowL = analysisL[split].processLow(l); val highL = analysisL[split].processHigh(l)
                val lowR = analysisR[split].processLow(r); val highR = analysisR[split].processHigh(r)
                bandEnergy[split] += lowL.toDouble() * lowL + lowR.toDouble() * lowR
                l = highL; r = highR
                split++
            }
            bandEnergy[4] += l.toDouble() * l + r.toDouble() * r
            i++
        }
        var total = 0.0
        i = 0
        while (i < 5) { total += bandEnergy[i]; i++ }
        val overallDb = db(sqrt(total / (frameCount * 2.0)).toFloat())
        val breakThresholdDb = finiteOr(p.breakFreezeThresholdDb, DEFAULT_BREAK_FREEZE_DB)
        val bandKillThresholdDb = finiteOr(p.bandKillFreezeThresholdDb, DEFAULT_BAND_KILL_FREEZE_DB)
        val strength = finiteOr(p.strength, DEFAULT_STRENGTH).coerceIn(0f, 1f)
        val attackMs = finiteOr(p.attackMs, DEFAULT_ATTACK_MS).coerceIn(10f, 2000f)
        val releaseMs = finiteOr(p.releaseMs, DEFAULT_RELEASE_MS).coerceIn(20f, 5000f)
        breakFreeze = overallDb < breakThresholdDb
        var meanDb = 0f
        i = 0
        while (i < 5) {
            levelsDb[i] = db(sqrt(bandEnergy[i] / (frameCount * 2.0)).toFloat())
            meanDb += levelsDb[i] * 0.2f
            if (!baselineReady[i]) { baselineDb[i] = levelsDb[i]; baselineReady[i] = true }
            val killed = levelsDb[i] < baselineDb[i] + bandKillThresholdDb
            bandKillFreeze[i] = killed
            i++
        }
        if (!breakFreeze) {
            val attack = 1f - exp(-frameCount.toFloat() / (sampleRate * attackMs / 1000f))
            val release = 1f - exp(-frameCount.toFloat() / (sampleRate * releaseMs / 1000f))
            i = 0
            while (i < 5) {
                if (!bandKillFreeze[i]) {
                    baselineDb[i] += (levelsDb[i] - baselineDb[i]) * 0.001f
                    val target = (meanDb + safeTarget(p, i) - levelsDb[i]) * strength
                    val targetDb = target.coerceIn(-12f, 12f)
                    val coeff = if (targetDb < gainsDb[i]) attack else release
                    gainsDb[i] += (targetDb - gainsDb[i]) * coeff
                    gainsLinear[i] = 10f.pow(gainsDb[i] / 20f)
                }
                i++
            }
        }
        // Ramp each band gain per sample from the previous block's value to avoid zipper steps.
        i = 0
        while (i < 5) {
            rampCurrent[i] = prevGainsLinear[i]
            rampStep[i] = (gainsLinear[i] - prevGainsLinear[i]) / frameCount
            prevGainsLinear[i] = gainsLinear[i]
            i++
        }
        i = 0
        while (i < frameCount) {
            val originalL = finite(left[i]); val originalR = if (channelCount > 1) finite(right[i]) else originalL
            var l = originalL; var r = originalR
            var correctionL = 0f; var correctionR = 0f
            var split = 0
            while (split < 4) {
                val lowL = renderL[split].processLow(l); val highL = renderL[split].processHigh(l)
                val lowR = renderR[split].processLow(r); val highR = renderR[split].processHigh(r)
                rampCurrent[split] += rampStep[split]
                val deltaGain = rampCurrent[split] - 1f
                correctionL += lowL * deltaGain; correctionR += lowR * deltaGain
                l = highL; r = highR
                split++
            }
            rampCurrent[4] += rampStep[4]
            val topDelta = rampCurrent[4] - 1f
            correctionL += l * topDelta; correctionR += r * topDelta
            left[i] = finite(originalL + correctionL)
            if (channelCount > 1) right[i] = finite(originalR + correctionR)
            i++
        }
    }

    private fun safeTarget(settings: DynamicBalancerSettings, index: Int): Float {
        val value = if (settings.targetDb.size > index) settings.targetDb[index] else 0f
        return if (value.isFinite()) value.coerceIn(-12f, 12f) else 0f
    }
    private fun db(value: Float): Float = if (value > 1e-6f && value.isFinite()) (20f * log10(value)).coerceIn(-120f, 24f) else -120f
    private fun finite(value: Float) = if (value.isFinite() && abs(value) > 1e-20f) value else 0f
    private fun finiteOr(value: Float, fallback: Float) = if (value.isFinite()) value else fallback

    private companion object {
        const val DEFAULT_STRENGTH = 0.35f
        const val DEFAULT_ATTACK_MS = 180f
        const val DEFAULT_RELEASE_MS = 900f
        const val DEFAULT_BREAK_FREEZE_DB = -48f
        const val DEFAULT_BAND_KILL_FREEZE_DB = -30f
    }
}

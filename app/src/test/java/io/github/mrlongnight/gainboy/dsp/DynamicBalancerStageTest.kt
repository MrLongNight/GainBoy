package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.stages.DynamicBalancerStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class DynamicBalancerStageTest {
    @Test fun unityBandGainsRemainFlatAfterCrossoverSettles() {
        val stage = DynamicBalancerStage()
        stage.configure(48000, 2)
        val settings = DspSettings(dynamicBalancer = DynamicBalancerSettings(enabled = true, strength = 0f))
        val input = FloatArray(4096) { sin(2.0 * PI * 1000.0 * it / 48000.0).toFloat() * 0.2f }
        val left = input.copyOf(); val right = input.copyOf()
        stage.processBlock(left, right, left.size, settings)
        val inputRms = sqrt(input.sumOf { it.toDouble() * it } / input.size)
        val outputRms = sqrt(left.sumOf { it.toDouble() * it } / left.size)
        assertTrue("rms ratio=" + (outputRms / inputRms), kotlin.math.abs(20.0 * kotlin.math.log10(outputRms / inputRms)) < 0.3)
    }

    @Test fun nonFiniteParametersDoNotMuteAudioOrPoisonBandGains() {
        val stage = DynamicBalancerStage()
        stage.configure(48_000, 2)
        val settings = DspSettings(
            dynamicBalancer = DynamicBalancerSettings(
                enabled = true,
                targetDb = List(5) { Float.NaN },
                strength = Float.NaN,
                attackMs = Float.NaN,
                releaseMs = Float.POSITIVE_INFINITY,
                breakFreezeThresholdDb = Float.NaN,
                bandKillFreezeThresholdDb = Float.NaN
            )
        )
        val input = FloatArray(8_192) {
            (0.2 * sin(2.0 * PI * 1_000.0 * it / 48_000.0)).toFloat()
        }
        val left = input.copyOf()
        val right = input.copyOf()

        stage.processBlock(left, right, left.size, settings)

        val outputRms = sqrt(left.sumOf { it.toDouble() * it } / left.size)
        assertTrue("non-finite settings muted the output: rms=$outputRms", outputRms > 0.1)
        assertTrue("band gains must remain finite", stage.gainsDb.all { it.isFinite() })
        assertTrue("linear gains must not poison the audio path", left.all { it.isFinite() })
    }

    @Test fun disablingBalancerClearsStoredBandGainsAndFreezeState() {
        val stage = DynamicBalancerStage()
        stage.configure(48_000, 2)
        val active = DspSettings(
            dynamicBalancer = DynamicBalancerSettings(
                enabled = true,
                targetDb = listOf(-8f, 6f, -6f, 5f, -7f),
                strength = 1f,
                attackMs = 10f,
                releaseMs = 20f,
                breakFreezeThresholdDb = -120f,
                bandKillFreezeThresholdDb = -120f
            )
        )
        repeat(12) {
            val left = FloatArray(4096) { index ->
                (0.12 * sin(2.0 * PI * 100.0 * index / 48_000.0) +
                    0.18 * sin(2.0 * PI * 1_000.0 * index / 48_000.0) +
                    0.08 * sin(2.0 * PI * 9_000.0 * index / 48_000.0)).toFloat()
            }
            stage.processBlock(left, left.copyOf(), left.size, active)
        }
        assertTrue("test must first establish non-unity band gains", stage.gainsDb.any { kotlin.math.abs(it) > 0.1f })

        val disabled = active.copy(dynamicBalancer = active.dynamicBalancer.copy(enabled = false))
        val silence = FloatArray(512)
        stage.processBlock(silence, silence, silence.size, disabled)

        assertTrue("disabled balancer must clear all stored gains", stage.gainsDb.all { it == 0f })
        assertTrue("disabled balancer must clear stale freeze flags", stage.bandKillFreeze.none { it } && !stage.breakFreeze)
    }

    @Test fun breakAndBandKillFreezeHoldTheirGainValues() {
        val stage = DynamicBalancerStage()
        stage.configure(48000, 2)
        val settings = DspSettings(dynamicBalancer = DynamicBalancerSettings(
            enabled = true, targetDb = listOf(0f, 0f, 6f, 0f, 0f), strength = 1f,
            attackMs = 10f, releaseMs = 20f, breakFreezeThresholdDb = -48f,
            bandKillFreezeThresholdDb = -30f
        ))
        fun spectrum(includeLowMid: Boolean): FloatArray = FloatArray(8192) { index ->
            val t = index.toDouble() / 48000.0
            (0.02 * sin(2.0 * PI * 100.0 * t) + 0.02 * sin(2.0 * PI * 350.0 * t) +
             (if (includeLowMid) 0.7 * sin(2.0 * PI * 1000.0 * t) else 0.0) +
             0.02 * sin(2.0 * PI * 4000.0 * t) + 0.02 * sin(2.0 * PI * 10000.0 * t)).toFloat()
        }

        var signal = spectrum(true)
        stage.processBlock(signal, signal.copyOf(), signal.size, settings)
        val beforeBreak = stage.gainsDb[2]
        assertTrue(kotlin.math.abs(beforeBreak) > 1f)
        var breakReached = false
        var gainAtBreak = 0f
        repeat(8) {
            val silence = FloatArray(4096)
            stage.processBlock(silence, silence, silence.size, settings)
            if (stage.breakFreeze && !breakReached) {
                breakReached = true
                gainAtBreak = stage.gainsDb[2]
            }
        }
        assertTrue(breakReached)
        val afterBreak = FloatArray(4096)
        stage.processBlock(afterBreak, afterBreak, afterBreak.size, settings)
        assertEquals(gainAtBreak, stage.gainsDb[2], 0f)

        stage.reset()
        signal = spectrum(true)
        stage.processBlock(signal, signal.copyOf(), signal.size, settings)
        val beforeKill = stage.gainsDb[2]
        assertTrue(kotlin.math.abs(beforeKill) > 1f)
        var killReached = false
        var gainAtKill = 0f
        repeat(8) {
            val killedBand = spectrum(false)
            stage.processBlock(killedBand, killedBand.copyOf(), killedBand.size, settings)
            if (stage.bandKillFreeze[2] && !killReached) {
                killReached = true
                gainAtKill = stage.gainsDb[2]
            }
        }
        assertTrue(killReached)
        val killedAgain = spectrum(false)
        stage.processBlock(killedAgain, killedAgain.copyOf(), killedAgain.size, settings)
        assertEquals(gainAtKill, stage.gainsDb[2], 0f)
    }
}
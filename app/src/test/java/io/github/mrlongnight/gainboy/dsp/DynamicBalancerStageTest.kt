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
        val silence = FloatArray(4096)
        stage.processBlock(silence, silence, silence.size, settings)
        assertTrue(stage.breakFreeze)
        assertEquals(beforeBreak, stage.gainsDb[2], 0f)

        stage.reset()
        signal = spectrum(true)
        stage.processBlock(signal, signal.copyOf(), signal.size, settings)
        val beforeKill = stage.gainsDb[2]
        assertTrue(kotlin.math.abs(beforeKill) > 1f)
        val killedBand = spectrum(false)
        stage.processBlock(killedBand, killedBand.copyOf(), killedBand.size, settings)
        assertTrue(stage.bandKillFreeze[2])
        assertEquals(beforeKill, stage.gainsDb[2], 0f)
    }
}
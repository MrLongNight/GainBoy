package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.stages.DynamicBalancerStage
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
        assertTrue("rms ratio=\${outputRms / inputRms}", kotlin.math.abs(20.0 * kotlin.math.log10(outputRms / inputRms)) < 0.3)
    }

    @Test fun breakAndBandKillFreezeAreReported() {
        val stage = DynamicBalancerStage()
        stage.configure(48000, 2)
        val settings = DspSettings(dynamicBalancer = DynamicBalancerSettings(enabled = true, breakFreezeThresholdDb = -48f, bandKillFreezeThresholdDb = -12f))
        val silence = FloatArray(4096)
        stage.processBlock(silence, silence, silence.size, settings)
        assertTrue(stage.breakFreeze)
        stage.reset()
        val fullSpectrum = FloatArray(8192) { index ->
            val t = index.toDouble() / 48000.0
            (0.15 * sin(2.0 * PI * 100.0 * t) + 0.15 * sin(2.0 * PI * 350.0 * t) +
             0.15 * sin(2.0 * PI * 1000.0 * t) + 0.15 * sin(2.0 * PI * 4000.0 * t) +
             0.15 * sin(2.0 * PI * 10000.0 * t)).toFloat()
        }
        val fullRight = fullSpectrum.copyOf()
        stage.processBlock(fullSpectrum, fullRight, fullSpectrum.size, settings)
        val killedBand = FloatArray(8192) { index ->
            val t = index.toDouble() / 48000.0
            (0.15 * sin(2.0 * PI * 100.0 * t) + 0.15 * sin(2.0 * PI * 350.0 * t) +
             0.15 * sin(2.0 * PI * 4000.0 * t) + 0.15 * sin(2.0 * PI * 10000.0 * t)).toFloat()
        }
        val killedRight = killedBand.copyOf()
        stage.processBlock(killedBand, killedRight, killedBand.size, settings)
        assertTrue(stage.bandKillFreeze.any { it })
        assertTrue(stage.gainsDb.all { it.isFinite() })
    }
}
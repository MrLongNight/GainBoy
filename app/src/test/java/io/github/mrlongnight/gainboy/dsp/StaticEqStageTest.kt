package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.EqBand
import io.github.mrlongnight.gainboy.dsp.model.StaticEqSettings
import io.github.mrlongnight.gainboy.dsp.stages.StaticEqStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class StaticEqStageTest {
    @Test fun stableParametersStopRecomputingFilterCoefficientsAfterSmoothingSettles() {
        val stage = StaticEqStage()
        stage.configure(48_000, 2)
        val settings = DspSettings(
            staticEq = StaticEqSettings(
                subBassShelfDb = 6f,
                subBassShelfHz = 80f
            )
        )
        val left = FloatArray(1024) { 0.1f }
        val right = FloatArray(1024) { 0.1f }
        repeat(128) { stage.processBlock(left, right, left.size, settings) }
        val stableUpdates = stage.coefficientUpdateCount
        repeat(8) { stage.processBlock(left, right, left.size, settings) }
        assertEquals("unchanged EQ settings must not recalculate coefficients", stableUpdates, stage.coefficientUpdateCount)
    }

    @Test fun nonFiniteFrequencyAndQUseStableFallbacks() {
        val stage = StaticEqStage()
        stage.configure(48_000, 2)
        val settings = DspSettings(
            staticEq = StaticEqSettings(
                subBassShelfHz = Float.NaN,
                bands = listOf(EqBand(frequencyHz = Float.NaN, gainDb = 6f, q = Float.NaN))
            )
        )
        val left = FloatArray(1024)
        val right = FloatArray(1024)
        repeat(128) {
            left.fill(0.1f)
            right.fill(0.1f)
            stage.processBlock(left, right, left.size, settings)
        }
        val settledUpdates = stage.coefficientUpdateCount
        repeat(8) {
            left.fill(0.1f)
            right.fill(0.1f)
            stage.processBlock(left, right, left.size, settings)
        }

        assertEquals("invalid frequency/Q must resolve to stable defaults", settledUpdates, stage.coefficientUpdateCount)
        assertTrue(left.all { it.isFinite() } && right.all { it.isFinite() })
    }

    @Test fun disablingEqClearsOldFilterHistoryBeforeReEnable() {
        val stage = StaticEqStage()
        stage.configure(48_000, 2)
        val active = DspSettings(
            staticEq = StaticEqSettings(
                enabled = true,
                subBassShelfDb = 12f,
                subBassShelfHz = 55f
            )
        )
        val impulseL = FloatArray(1024)
        val impulseR = FloatArray(1024)
        impulseL[0] = 1f
        impulseR[0] = 1f
        stage.processBlock(impulseL, impulseR, impulseL.size, active)

        val disabled = active.copy(staticEq = active.staticEq.copy(enabled = false))
        val bypassL = FloatArray(64)
        val bypassR = FloatArray(64)
        stage.processBlock(bypassL, bypassR, bypassL.size, disabled)

        val resumedL = FloatArray(512)
        val resumedR = FloatArray(512)
        stage.processBlock(resumedL, resumedR, resumedL.size, active)

        assertTrue("re-enabled EQ emitted stale pre-bypass filter history", resumedL.all { kotlin.math.abs(it) < 1e-6f })
        assertTrue("right EQ emitted stale pre-bypass filter history", resumedR.all { kotlin.math.abs(it) < 1e-6f })
    }

    @Test fun flatEqKeepsSignalStable() {
        val stage = StaticEqStage()
        stage.configure(48000, 2)
        val left = FloatArray(512) { sin(2.0 * Math.PI * 440.0 * it / 48000.0).toFloat() }
        val right = left.copyOf()
        val settings = DspSettings(staticEq = StaticEqSettings(subBassShelfDb = 0f))
        stage.processBlock(left, right, left.size, settings)
        var error = 0f
        for (i in left.indices) error = maxOf(error, kotlin.math.abs(left[i] - right[i]))
        assertEquals(0f, error, 1e-6f)
        assertTrue(left.all { it.isFinite() })
    }
}

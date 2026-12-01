package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.SidechainAgcSettings
import io.github.mrlongnight.gainboy.dsp.stages.SidechainAgcStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SidechainAgcStageTest {
    @Test fun unchangedSidechainHpfDoesNotRecalculateBiquadCoefficients() {
        val stage = SidechainAgcStage()
        stage.configure(48_000, 2)
        val settings = DspSettings(
            sidechainAgc = SidechainAgcSettings(enabled = true, sidechainHpfHz = 150f)
        )
        val left = FloatArray(1024) { 0.1f }
        val right = FloatArray(1024) { 0.1f }
        repeat(4) { stage.processBlock(left, right, left.size, settings) }
        val stableUpdates = stage.highPassCoefficientUpdateCount
        repeat(8) { stage.processBlock(left, right, left.size, settings) }
        assertEquals("unchanged HPF must not recalculate coefficients", stableUpdates, stage.highPassCoefficientUpdateCount)
    }

    @Test fun changingSidechainHpfRecalculatesBothChannelsOnce() {
        val stage = SidechainAgcStage()
        stage.configure(48_000, 2)
        val left = FloatArray(1024) { 0.1f }
        val right = FloatArray(1024) { 0.1f }
        val original = DspSettings(sidechainAgc = SidechainAgcSettings(enabled = true, sidechainHpfHz = 150f))
        stage.processBlock(left, right, left.size, original)
        val updates = stage.highPassCoefficientUpdateCount
        val changed = DspSettings(sidechainAgc = SidechainAgcSettings(enabled = true, sidechainHpfHz = 250f))
        stage.processBlock(left, right, left.size, changed)
        assertEquals(updates + 2, stage.highPassCoefficientUpdateCount)
    }

    @Test fun disablingAndReEnablingAgcDoesNotRestoreAStaleBoost() {
        val stage = SidechainAgcStage()
        stage.configure(48_000, 2)
        val active = DspSettings(
            sidechainAgc = SidechainAgcSettings(
                enabled = true,
                targetLufs = -6f,
                targetRmsDb = -6f,
                maxBoostDb = 6f,
                attackMs = 50f,
                releaseMs = 100f,
                freezeThresholdDb = -72f
            )
        )
        repeat(8) {
            val left = FloatArray(8192) {
                (0.01 * kotlin.math.cos(2.0 * PI * 1_000.0 * it / 48_000.0)).toFloat()
            }
            stage.processBlock(left, left.copyOf(), left.size, active)
        }
        assertTrue("test must first establish a real AGC boost", stage.currentGainDb > 4f)

        val disabled = active.copy(sidechainAgc = active.sidechainAgc.copy(enabled = false))
        val bypassed = FloatArray(512) { 0.2f }
        stage.processBlock(bypassed, bypassed.copyOf(), bypassed.size, disabled)
        assertEquals("disabled AGC must clear its stored gain", 0f, stage.currentGainDb, 0f)

        val resumed = FloatArray(512) {
            (0.2 * kotlin.math.cos(2.0 * PI * 1_000.0 * it / 48_000.0)).toFloat()
        }
        stage.processBlock(resumed, resumed.copyOf(), resumed.size, active)
        assertTrue("re-enabled AGC applied a stale boost on the first frame: ${resumed[0]}", resumed[0] < 0.25f)
    }

    @Test fun nonFiniteParametersUseDefaultsAndKeepHpfCoefficientsStable() {
        val stage = SidechainAgcStage()
        stage.configure(48_000, 2)
        val settings = DspSettings(
            sidechainAgc = SidechainAgcSettings(
                enabled = true,
                targetLufs = Float.NaN,
                targetRmsDb = Float.POSITIVE_INFINITY,
                sidechainHpfHz = Float.NaN,
                maxBoostDb = Float.NaN,
                attackMs = Float.NaN,
                releaseMs = Float.NEGATIVE_INFINITY,
                freezeThresholdDb = Float.NaN
            )
        )
        repeat(48) {
            val left = FloatArray(1024) {
                (0.01 * sin(2.0 * PI * 1_000.0 * it / 48_000.0)).toFloat()
            }
            stage.processBlock(left, left.copyOf(), left.size, settings)
        }

        assertTrue("invalid thresholds must not freeze the AGC", stage.currentGainDb > 0.5f)
        assertTrue("fallback max boost must remain bounded", stage.currentGainDb <= 6.01f)
        assertEquals("invalid HPF must resolve once to its default", 2, stage.highPassCoefficientUpdateCount)
    }

    @Test fun gradualDjBreakHoldsSidechainGainInsteadOfBoostingTheBreak() {
        val stage = SidechainAgcStage()
        stage.configure(48_000, 2)
        val settings = DspSettings(
            sidechainAgc = SidechainAgcSettings(
                enabled = true,
                targetLufs = -6f,
                targetRmsDb = -6f,
                sidechainHpfHz = 150f,
                maxBoostDb = 12f,
                attackMs = 50f,
                releaseMs = 100f,
                freezeThresholdDb = -72f
            )
        )
        val left = FloatArray(480)
        val right = FloatArray(480)
        var firstFrame = 0

        repeat(200) {
            fillSine(left, 0.30f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, settings)
            firstFrame += left.size
        }
        val beatGainDb = stage.currentGainDb

        repeat(300) { block ->
            val progress = block / 299.0
            val amplitude = (0.30 * Math.pow(10.0, -progress)).toFloat()
            fillSine(left, amplitude, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, settings)
            firstFrame += left.size
        }

        assertTrue(
            "A gradual DJ break must freeze the sidechain gain instead of lifting the break",
            stage.currentGainDb <= beatGainDb + 2f
        )
    }

    private fun fillSine(values: FloatArray, amplitude: Float, firstFrame: Int) {
        var index = 0
        while (index < values.size) {
            values[index] = (amplitude * sin(2.0 * PI * 1_000.0 * (firstFrame + index) / 48_000.0))
                .toFloat()
            index++
        }
    }

    @Test fun fortyHertzSubDoesNotCauseStrongDuckingWithHighPassSidechain() {
        val stage = SidechainAgcStage()
        stage.configure(48000, 2)
        val settings = DspSettings(sidechainAgc = SidechainAgcSettings(enabled = true, sidechainHpfHz = 150f, targetRmsDb = -18f, maxBoostDb = 6f))
        val left = FloatArray(8192) { sin(2.0 * PI * 40.0 * it / 48000.0).toFloat() * 0.8f }
        val right = left.copyOf()
        repeat(4) { stage.processBlock(left, right, left.size, settings) }
        assertTrue("AGC must not duck sub bass: \${stage.currentGainDb}", stage.currentGainDb >= 0f)
    }

    @Test fun quietSignalIsRaisedWithinConfiguredMaximum() {
        val stage = SidechainAgcStage()
        stage.configure(48000, 2)
        val settings = DspSettings(sidechainAgc = SidechainAgcSettings(enabled = true, sidechainHpfHz = 150f, targetRmsDb = -12f, maxBoostDb = 6f, freezeThresholdDb = -60f))
        val left = FloatArray(8192) { sin(2.0 * PI * 1000.0 * it / 48000.0).toFloat() * 0.01f }
        val right = left.copyOf()
        repeat(8) { stage.processBlock(left, right, left.size, settings) }
        assertTrue(stage.currentGainDb > 0.5f && stage.currentGainDb <= 6.01f)
    }
}
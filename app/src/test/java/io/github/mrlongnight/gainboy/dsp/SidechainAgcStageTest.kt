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
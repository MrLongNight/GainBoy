package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.SidechainAgcSettings
import io.github.mrlongnight.gainboy.dsp.stages.SidechainAgcStage
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SidechainAgcStageTest {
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
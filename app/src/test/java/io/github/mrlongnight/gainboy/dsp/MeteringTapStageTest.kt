package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.stages.MeteringTapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteringTapStageTest {
    @Test
    fun snapshotReadReturnsThePublishedReusableBuffer() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val initial = stage.readSnapshot()
        assertSame(initial, stage.readSnapshot())

        val left = FloatArray(256) { index -> if (index % 2 == 0) 0.25f else -0.25f }
        val right = FloatArray(256) { index -> if (index % 2 == 0) 0.5f else -0.5f }
        stage.captureInput(left, right, 256)
        stage.processBlock(left, right, 256, DspSettings())

        val published = stage.readSnapshot()
        assertNotSame(initial, published)
        assertSame(published, stage.readSnapshot())
        assertEquals(64, published.fftBins.size)
        assertEquals(5, published.balancerGainsDb.size)
        assertEquals(5, published.bandKillFreeze.size)
        assertEquals(0.25f, published.inputPeakL, 0.001f)
        assertEquals(0.5f, published.outputPeakR, 0.001f)
    }

    @Test
    fun emptyMeteringSnapshotIsSingletonAndPreallocated() {
        val first = DspMetering.EMPTY
        val second = DspMetering.EMPTY
        assertSame(first, second)
        assertEquals(64, first.fftBins.size)
        assertEquals(5, first.balancerGainsDb.size)
        assertEquals(5, first.bandKillFreeze.size)
    }
    @Test
    fun shortTermLufsSmoothsPowerAcrossAudioBlocks() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val settings = DspSettings()
        val loud = FloatArray(48_000) { 0.5f }
        stage.processBlock(loud, loud, loud.size, settings)
        val loudLufs = stage.readSnapshot().shortTermLufs

        val silence = FloatArray(48_000)
        stage.processBlock(silence, silence, silence.size, settings)
        val afterSilence = stage.readSnapshot().shortTermLufs

        assertTrue("short-term loudness must decay during silence", afterSilence < loudLufs)
        assertTrue("short-term loudness must not collapse to a single-block momentary value", afterSilence > loudLufs - 5f)
    }

}

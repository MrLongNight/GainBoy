package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.stages.MeteringTapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteringTapStageTest {
    @Test
    fun copiedSnapshotRemainsStableAfterEngineBuffersAreReused() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val uiSnapshot = DspMeteringSnapshot()
        val left = FloatArray(256) { 0.25f }
        val right = FloatArray(256) { 0.5f }

        stage.captureInput(left, right, left.size)
        stage.processBlock(left, right, left.size, DspSettings())
        stage.copySnapshotTo(uiSnapshot)
        assertEquals(0.25f, uiSnapshot.outputPeakL, 0.001f)
        assertEquals(0.5f, uiSnapshot.outputPeakR, 0.001f)

        left.fill(0.75f)
        right.fill(0.375f)
        repeat(4) {
            stage.captureInput(left, right, left.size)
            stage.processBlock(left, right, left.size, DspSettings())
        }

        assertEquals("UI-owned copy must not be overwritten by audio double-buffer reuse", 0.25f, uiSnapshot.outputPeakL, 0.001f)
        assertEquals(0.5f, uiSnapshot.outputPeakR, 0.001f)
    }

    @Test
    fun concurrentSnapshotCopiesNeverObservePartiallyPublishedStereoFrames() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val left = FloatArray(128)
        val right = FloatArray(128)
        val writer = Thread {
            repeat(2_000) { index ->
                val level = ((index % 8) + 1) / 10f
                left.fill(level)
                right.fill(level * 0.5f)
                stage.captureInput(left, right, left.size)
                stage.processBlock(left, right, left.size, DspSettings())
            }
        }.apply { isDaemon = true }
        val snapshot = DspMeteringSnapshot()
        var inconsistent = false
        writer.start()
        while (writer.isAlive) {
            stage.copySnapshotTo(snapshot)
            if (kotlin.math.abs(snapshot.outputPeakR - snapshot.outputPeakL * 0.5f) > 0.001f ||
                kotlin.math.abs(snapshot.outputRmsR - snapshot.outputRmsL * 0.5f) > 0.001f
            ) inconsistent = true
        }
        writer.join()
        assertTrue("seqlock copies must observe one complete stereo snapshot", !inconsistent)
    }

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
    fun publishesStereoRmsAfterApproximatelyFiftyMillisecondsAndReusesPreallocatedFrames() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val left = FloatArray(2_400) { 0.25f }
        val right = FloatArray(2_400) { 0.5f }

        val previousPublishedFrame = StereoRmsEvents.flow.replayCache.lastOrNull()
        stage.processBlock(left, right, 1_200, DspSettings())
        assertSame(
            "No new event should be published before the 50 ms window is filled",
            previousPublishedFrame,
            StereoRmsEvents.flow.replayCache.lastOrNull()
        )

        stage.processBlock(left, right, 1_200, DspSettings())
        val firstFrame = StereoRmsEvents.flow.replayCache.single()
        assertEquals(0.25f, firstFrame[0], 0.001f)
        assertEquals(0.5f, firstFrame[1], 0.001f)

        val identities = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<FloatArray, Boolean>()
        )
        identities.add(firstFrame)
        repeat(8) {
            stage.processBlock(left, right, left.size, DspSettings())
            identities.add(StereoRmsEvents.flow.replayCache.single())
        }

        assertEquals("Replay keeps only the newest stereo frame", 1, StereoRmsEvents.flow.replayCache.size)
        assertTrue("Audio-thread event buffers must be reused, not allocated per emission", identities.size <= 4)
    }


    @Test
    fun emittedRmsPayloadDoesNotChangeWhenAudioThreadReusesItsFramePool() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val left = FloatArray(2_400) { 0.25f }
        val right = FloatArray(2_400) { 0.5f }

        stage.processBlock(left, right, left.size, DspSettings())
        val firstPublishedFrame = StereoRmsEvents.flow.replayCache.single()
        val firstLeft = firstPublishedFrame[0]
        val firstRight = firstPublishedFrame[1]

        repeat(8) {
            left.fill(0.75f)
            right.fill(0.375f)
            stage.processBlock(left, right, left.size, DspSettings())
        }

        assertEquals(
            "An emitted frame must not be mutated by reuse of the audio-thread pool",
            firstLeft,
            firstPublishedFrame[0],
            0f
        )
        assertEquals(firstRight, firstPublishedFrame[1], 0f)
    }

    @Test
    fun resumingMeteringDoesNotReusePeaksOrSpectrumFromBeforeBackgrounding() {
        val stage = MeteringTapStage()
        stage.configure(sampleRate = 48_000, channelCount = 2)
        val loud = FloatArray(256) { 0.8f }
        val silent = FloatArray(256)

        stage.captureInput(loud, loud, loud.size)
        stage.processBlock(loud, loud, loud.size, DspSettings())
        assertEquals(0.8f, stage.readSnapshot().inputPeakL, 0.001f)

        // Simulate a pause where no audio callbacks run while metering is disabled.
        stage.setMeteringEnabled(false)
        stage.setMeteringEnabled(true)

        stage.captureInput(silent, silent, silent.size)
        stage.processBlock(silent, silent, silent.size, DspSettings())

        assertEquals(0f, stage.readSnapshot().inputPeakL, 0.001f)
        assertEquals(0f, stage.readSnapshot().inputRmsL, 0.001f)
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

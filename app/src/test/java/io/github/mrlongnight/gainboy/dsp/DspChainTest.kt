package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class DspChainTest {
    @Test
    fun configureStartsAtTheTargetGainAndLaterChangesUseOneCombinedRamp() {
        val chain = DspChain(
            DspSettings(
                automaticTrimDb = 0f,
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        chain.configure(48_000, 2)
        val initialGain = 10f.pow(-6f / 20f)
        val initialLeft = FloatArray(8) { 0.5f }
        val initialRight = initialLeft.copyOf()
        chain.processBlock(initialLeft, initialRight, initialLeft.size)

        assertEquals("The first configured block must not start at unity gain",
            0.5f * initialGain, initialLeft[0], 1e-6f)

        chain.updateSettings(DspSettings(
            automaticTrimDb = 2f,
            limiter = LookaheadLimiterSettings(enabled = false)
        ))
        val changedLeft = FloatArray(8) { 0.5f }
        val changedRight = changedLeft.copyOf()
        chain.processBlock(changedLeft, changedRight, changedLeft.size)

        assertEquals("The next block begins at the previous combined gain",
            0.5f * initialGain, changedLeft[0], 1e-5f)
        assertTrue("The combined gain ramp moves toward the new target",
            changedLeft.last() > changedLeft.first())
    }

    @Test
    fun automaticTrimUsesASixHundredMillisecondSmoothingTimeConstant() {
        val chain = DspChain(
            DspSettings(
                automaticTrimDb = 0f,
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        chain.configure(48_000, 2)
        chain.updateSettings(DspSettings(
            automaticTrimDb = 6f,
            limiter = LookaheadLimiterSettings(enabled = false)
        ))
        val left = FloatArray(14_400) { 0.1f }
        val right = left.copyOf()

        chain.processBlock(left, right, left.size)

        val fixedPreGain = 10f.pow(GainPolicy.PRE_GAIN_DB / 20f)
        val measuredTrimGain = left.last() / (0.1f * fixedPreGain)
        assertTrue("static trim should be partway through its 600-ms ramp",
            measuredTrimGain in 1.35f..1.45f)
        val appliedTrimDb = chain.readMeteringSnapshot().trimGainDb
        assertEquals(20f * kotlin.math.log10(measuredTrimGain), appliedTrimDb, 0.01f)
        assertTrue("metering reports the applied trim, not the +6 dB target",
            appliedTrimDb in 2.5f..3.2f)
    }

    @Test
    fun fixedPreGainAndStaticTrimAreCappedAtEighteenDecibels() {
        val chain = DspChain(
            DspSettings(
                automaticTrimDb = 24f,
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        chain.configure(48_000, 2)
        val left = FloatArray(96_000) { 0.01f }
        val right = left.copyOf()

        chain.processBlock(left, right, left.size)

        val measuredGain = left.last() / 0.01f
        assertTrue("total pre-gain must be able to reach +18 dB", measuredGain > 7.5f)
        assertTrue("total pre-gain must not exceed +18 dB", measuredGain <= 7.95f)
    }

    @Test
    fun configureResetsStagesBeforeInstallingTheNewAudioFormat() {
        val source = File(projectRoot(), "app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt").readText()
        val configureStart = source.indexOf("fun configure(sampleRate: Int, channelCount: Int) {")
        val resetStart = source.indexOf("\n    fun reset()", configureStart)
        assertTrue("DspChain.configure must be present", configureStart >= 0)
        assertTrue("DspChain.reset must follow configure", resetStart > configureStart)
        val configureBody = source.substring(configureStart, resetStart)
        val stageReset = configureBody.indexOf("resetStages()")
        val formatChange = configureBody.indexOf("this.sampleRate =")
        assertTrue(
            "Limiter state must be cleared before the new format is applied",
            stageReset >= 0 && formatChange >= 0 && stageReset < formatChange
        )
    }

    @Test
    fun settingsPublicationSanitizesTrimBeforeAtomicallyApplyingTheSnapshot() {
        val chain = DspChain()
        val updated = DspSettings(
            automaticTrimDb = Float.NaN,
            limiter = LookaheadLimiterSettings(driveDb = 4f, makeupDb = -3f)
        )

        chain.updateSettings(updated)

        assertEquals(0f, chain.currentSettings().automaticTrimDb, 0f)
        assertEquals(0f, chain.currentSettings().limiter.driveDb, 0f)
        assertEquals(0f, chain.currentSettings().limiter.makeupDb, 0f)
    }

    @Test
    fun sampleRateChangesAndClippingStayFiniteAndBelowCeiling() {
        val chain = DspChain(DspSettings(limiter = LookaheadLimiterSettings(ceilingDbtp = -1f)))
        chain.configure(44_100, 2)
        val left = FloatArray(4096) { if (it % 113 == 0) 8f else 0.8f }
        val right = left.copyOf()
        chain.processBlock(left, right, left.size)
        chain.configure(48_000, 2)
        chain.processBlock(left, right, left.size)
        val ceiling = 0.891251f + 1e-5f
        assertTrue(left.all { it.isFinite() && kotlin.math.abs(it) <= ceiling })
        assertTrue(right.all { it.isFinite() && kotlin.math.abs(it) <= ceiling })
    }

    @Test
    fun completeGainLimiterAndMeteringPipelineProducesFiniteAudio() {
        val chain = DspChain(
            DspSettings(
                automaticTrimDb = 5f,
                limiter = LookaheadLimiterSettings(ceilingDbtp = -1f)
            )
        )
        chain.configure(48_000, 2)
        val left = FloatArray(8192) { (it % 97 - 48) / 100f }
        val right = left.copyOf()

        chain.processBlock(left, right, left.size)

        assertTrue(left.all { it.isFinite() })
        assertTrue(right.all { it.isFinite() })
        val snapshot = chain.readMeteringSnapshot()
        assertEquals(64, snapshot.fftBins.size)
        assertTrue(snapshot.outputPeakL > 0f)
    }

    @Test
    fun endOfStreamDrainMatchesTheLastAppliedLookaheadSetting() {
        val chain = DspChain(
            DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 5f))
        )
        chain.configure(48_000, 2)
        val left = FloatArray(64)
        val right = FloatArray(64)
        chain.processBlock(left, right, left.size)

        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 1f)))
        assertEquals(240, chain.lookaheadLatencySamples)
    }

    @Test
    fun lookaheadLatencyUsesActualSampleCountAndTracksLimiterState() {
        val chain = DspChain()
        chain.configure(44_100, 2)
        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 5f)))
        assertEquals(4_988L, chain.lookaheadLatencyUs)

        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 0f)))
        assertEquals(22L, chain.lookaheadLatencyUs)

        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(enabled = false)))
        assertEquals(0L, chain.lookaheadLatencyUs)
    }

    @Test
    fun flushForSeekClearsLimiterDelayAndMeterSnapshots() {
        val chain = DspChain(
            DspSettings(
                automaticTrimDb = 2.5f,
                limiter = LookaheadLimiterSettings(lookaheadMs = 5f)
            )
        )
        chain.configure(48_000, 2)
        chain.setMeteringActive(true)
        val left = FloatArray(1024)
        val right = FloatArray(1024)
        repeat(160) {
            left.fill(0.6f)
            right.fill(0.6f)
            chain.processBlock(left, right, left.size)
        }

        assertTrue("the limiter must have active delay", chain.lookaheadLatencySamples > 0)
        assertTrue("metering must contain the preceding programme", chain.readMeteringSnapshot().outputPeakL > 0f)
        assertEquals(2.5f, chain.readMeteringSnapshot().trimGainDb, 0.0001f)
        assertTrue(StereoRmsEvents.readLatest().leftPeak > 0f)

        chain.flushForSeek()

        assertEquals(0, chain.lookaheadLatencySamples)
        val clearedMeters = chain.readMeteringSnapshot()
        assertEquals(0f, clearedMeters.inputPeakL, 0f)
        assertEquals(0f, clearedMeters.outputPeakL, 0f)
        assertEquals(0f, clearedMeters.limiterGainReductionDb, 0f)
        assertEquals(0f, clearedMeters.trimGainDb, 0f)
        assertEquals(0f, StereoRmsEvents.readLatest().leftPeak, 0f)
    }

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "AGENTS.md").isFile && current.parentFile != null) {
            current = current.parentFile!!
        }
        check(File(current, "AGENTS.md").isFile) { "Could not locate repository root" }
        return current
    }
}

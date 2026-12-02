package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.AutoLevelSettings
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.stages.AutoLevelStage
import io.github.mrlongnight.gainboy.dsp.model.EqBand
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.model.SidechainAgcSettings
import io.github.mrlongnight.gainboy.dsp.model.StaticEqSettings
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DspChainTest {

    @Test
    fun gainRampsStartAtThePreviousBlockGain() {
        val chain = DspChain(
            DspSettings(
                preGainDb = -6f,
                outputTrimDb = -3f,
                autoLevel = AutoLevelSettings(enabled = false),
                limiter = LookaheadLimiterSettings(enabled = false)
            )
        )
        chain.configure(48_000, 2)
        val left = FloatArray(8) { 0.5f }
        val right = left.copyOf()

        chain.processBlock(left, right, left.size)

        assertEquals("The first sample must use the previous block gain", 0.5f, left[0], 1e-6f)
        assertEquals("The first stereo sample must use the previous block gain", 0.5f, right[0], 1e-6f)
        assertTrue("The ramp should move toward the new gain over the block", left.last() < left.first())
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
            "Existing stage/filter/delay state must be cleared before the new format is applied",
            stageReset >= 0 && formatChange >= 0 && stageReset < formatChange
        )
    }

    @Test
    fun updateSettingsNeverReconfiguresLiveStagesFromThePublishingThread() {
        val source = File(projectRoot(), "app/src/main/java/io/github/mrlongnight/gainboy/dsp/DspChain.kt").readText()
        val updateStart = source.indexOf("fun updateSettings(value: DspSettings)")
        val updateEnd = source.indexOf("\n    fun currentSettings()", updateStart)
        assertTrue("DspChain.updateSettings must exist", updateStart >= 0)
        assertTrue("DspChain.updateSettings body must be identifiable", updateEnd > updateStart)
        val updateBody = source.substring(updateStart, updateEnd)

        assertTrue("Settings publication may lazily prepare advanced stages",
            updateBody.contains("ensureAdvancedStages()"))
        assertTrue("Settings publication must not reconfigure stages while processBlock may be using them",
            !updateBody.contains("configureAdvancedStages()"))
        assertTrue("Settings must be published only after newly created stages are ready",
            updateBody.indexOf("ensureAdvancedStages()") < updateBody.indexOf("settings.set(frozen)"))
    }

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "AGENTS.md").isFile && current.parentFile != null) {
            current = current.parentFile!!
        }
        check(File(current, "AGENTS.md").isFile) { "Could not locate repository root" }
        return current
    }

    @Test fun masterBypassKeepsLiveMetersRunningWithoutChangingAudio() {
        val chain = DspChain(DspSettings(masterBypass = true))
        chain.configure(48_000, 2)
        chain.setMeteringActive(true)
        val left = FloatArray(2048) { (0.5 * kotlin.math.sin(2.0 * Math.PI * 1000.0 * it / 48_000.0)).toFloat() }
        val right = left.copyOf()
        val expectedLeft = left.copyOf()
        val expectedRight = right.copyOf()

        chain.processBlock(left, right, left.size)

        assertArrayEquals(expectedLeft, left, 0f)
        assertArrayEquals(expectedRight, right, 0f)
        val meters = chain.readMeteringSnapshot()
        assertTrue("bypass must still publish output peak", meters.outputPeakL > 0.49f)
        assertTrue("bypass must still publish output RMS", meters.outputRmsL > 0.3f)
        assertTrue("bypass must report no limiter gain reduction", meters.limiterGainReductionDb == 0f)
    }

    @Test fun masterBypassIsBitIdentical() {
        val chain = DspChain(DspSettings(masterBypass = true))
        chain.configure(48000, 2)
        val left = floatArrayOf(0f, 0.1f, -0.3f, Float.NaN, 1f)
        val right = floatArrayOf(-0f, 0.2f, 0.4f, 0.5f, -1f)
        val expectedL = left.copyOf(); val expectedR = right.copyOf()
        chain.processBlock(left, right, left.size)
        assertArrayEquals(expectedL, left, 0f); assertArrayEquals(expectedR, right, 0f)
    }

    @Test fun sampleRateChangesAndClippingStayFiniteAndBelowCeiling() {
        val chain = DspChain(DspSettings(limiter = LookaheadLimiterSettings(ceilingDbtp = -1f)))
        chain.configure(44100, 2)
        val left = FloatArray(4096) { if (it % 113 == 0) 8f else 0.8f }
        val right = left.copyOf()
        chain.processBlock(left, right, left.size)
        chain.configure(48000, 2); chain.processBlock(left, right, left.size)
        val ceiling = 0.891251f + 1e-5f
        assertTrue(left.all { it.isFinite() && kotlin.math.abs(it) <= ceiling })
        assertTrue(right.all { it.isFinite() && kotlin.math.abs(it) <= ceiling })
    }

    @Test
    fun advancedStagesAreNotConstructedUntilTheFeatureIsEnabled() {
        val chain = DspChain()
        assertNull(advancedStage(chain, "staticEq"))
        assertNull(advancedStage(chain, "balancer"))
        assertNull(advancedStage(chain, "agc"))

        chain.configure(48_000, 2)
        assertNull(advancedStage(chain, "staticEq"))
        assertNull(advancedStage(chain, "balancer"))
        assertNull(advancedStage(chain, "agc"))

        chain.updateSettings(DspSettings(advancedDspEnabled = true))
        assertNotNull(advancedStage(chain, "staticEq"))
        assertNotNull(advancedStage(chain, "balancer"))
        assertNotNull(advancedStage(chain, "agc"))
    }

    @Test
    fun advancedSettingsHaveNoAudioEffectWhileTheGlobalFeatureFlagIsOff() {
        val standard = DspChain(DspSettings())
        val disabledAdvanced = DspChain(
            DspSettings(
                staticEq = StaticEqSettings(enabled = true, subBassShelfDb = 9f),
                dynamicBalancer = DynamicBalancerSettings(enabled = true, targetDb = listOf(6f, 4f, 2f, -2f, -4f)),
                sidechainAgc = SidechainAgcSettings(enabled = true, maxBoostDb = 12f),
                advancedDspEnabled = false
            )
        )
        standard.configure(48_000, 2)
        disabledAdvanced.configure(48_000, 2)

        val inputLeft = FloatArray(4_096) { (it % 127 - 63) / 90f }
        val inputRight = FloatArray(4_096) { (it % 89 - 44) / 80f }
        val standardLeft = inputLeft.copyOf()
        val standardRight = inputRight.copyOf()
        val disabledLeft = inputLeft.copyOf()
        val disabledRight = inputRight.copyOf()
        standard.processBlock(standardLeft, standardRight, standardLeft.size)
        disabledAdvanced.processBlock(disabledLeft, disabledRight, disabledLeft.size)

        assertArrayEquals(standardLeft, disabledLeft, 0f)
        assertArrayEquals(standardRight, disabledRight, 0f)
        assertNull(advancedStage(disabledAdvanced, "staticEq"))
        assertNull(advancedStage(disabledAdvanced, "balancer"))
        assertNull(advancedStage(disabledAdvanced, "agc"))
    }

    @Test fun completeDynamicPipelineProducesFiniteAudioAndMetering() {
        val chain = DspChain(
            DspSettings(
                advancedDspEnabled = true,
                dynamicBalancer = DynamicBalancerSettings(enabled = true),
                sidechainAgc = SidechainAgcSettings(enabled = true)
            )
        )
        chain.configure(48000, 2)
        val left = FloatArray(8192) { (it % 97 - 48) / 100f }; val right = left.copyOf()
        chain.processBlock(left, right, left.size)
        assertTrue(left.all { it.isFinite() }); assertTrue(right.all { it.isFinite() })
        val snapshot = chain.readMeteringSnapshot()
        assertTrue(snapshot.fftBins.size == 64); assertTrue(snapshot.balancerGainsDb.size == 5)
    }
    @Test fun bypassClearsDelayedAudioBeforeProcessingResumes() {
        val limiter = LookaheadLimiterSettings(ceilingDbtp = -1f, lookaheadMs = 10f)
        val chain = DspChain(DspSettings(limiter = limiter))
        chain.configure(48000, 2)

        val warmLeft = FloatArray(1024)
        val warmRight = FloatArray(1024)
        warmLeft[900] = 0.75f
        warmRight[900] = 0.75f
        chain.processBlock(warmLeft, warmRight, warmLeft.size)

        val bypassLeft = floatArrayOf(0.125f, -0.25f, 0.5f, -0.75f)
        val bypassRight = floatArrayOf(-0.125f, 0.25f, -0.5f, 0.75f)
        val expectedLeft = bypassLeft.copyOf()
        val expectedRight = bypassRight.copyOf()
        chain.updateSettings(DspSettings(masterBypass = true, limiter = limiter))
        chain.processBlock(bypassLeft, bypassRight, bypassLeft.size)
        assertArrayEquals(expectedLeft, bypassLeft, 0f)
        assertArrayEquals(expectedRight, bypassRight, 0f)

        chain.updateSettings(DspSettings(limiter = limiter))
        val afterBypassLeft = FloatArray(1024)
        val afterBypassRight = FloatArray(1024)
        chain.processBlock(afterBypassLeft, afterBypassRight, afterBypassLeft.size)
        assertTrue("pre-bypass samples leaked out after bypass", afterBypassLeft.all { kotlin.math.abs(it) < 1e-6f })
        assertTrue("pre-bypass samples leaked out after bypass", afterBypassRight.all { kotlin.math.abs(it) < 1e-6f })
    }

    @Test fun endOfStreamDrainMatchesTheLastAppliedLookaheadSetting() {
        val chain = DspChain(
            DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 5f))
        )
        chain.configure(48_000, 2)
        val left = FloatArray(64)
        val right = FloatArray(64)
        chain.processBlock(left, right, left.size)

        // A control change after the final input block must not change how many
        // frames are required to drain the delay line that already contains audio.
        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 1f)))
        assertEquals(240, chain.lookaheadLatencySamples)
    }

    @Test fun lookaheadLatencyUsesActualSampleCountAndTracksLimiterState() {
        val chain = DspChain()
        chain.configure(44_100, 2)
        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 5f)))
        assertEquals(4_988L, chain.lookaheadLatencyUs)

        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 0f)))
        assertEquals(22L, chain.lookaheadLatencyUs)

        chain.updateSettings(DspSettings(limiter = LookaheadLimiterSettings(enabled = false)))
        assertEquals(0L, chain.lookaheadLatencyUs)

        chain.updateSettings(
            DspSettings(masterBypass = true, limiter = LookaheadLimiterSettings(lookaheadMs = 5f))
        )
        assertEquals(0L, chain.lookaheadLatencyUs)
    }

    @Test
    fun flushForSeekClearsTransientStateAndMetersButKeepsAutoLevelReference() {
        val chain = DspChain(
            DspSettings(
                advancedDspEnabled = true,
                autoLevel = AutoLevelSettings(enabled = true),
                staticEq = StaticEqSettings(enabled = true, subBassShelfDb = 6f),
                dynamicBalancer = DynamicBalancerSettings(enabled = true),
                sidechainAgc = SidechainAgcSettings(enabled = true),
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

        val autoLevel = chain.javaClass.getDeclaredField("autoLevel")
            .apply { isAccessible = true }
            .get(chain) as AutoLevelStage
        val heldGainDb = autoLevel.currentGainDb
        val envelopePower = doubleField(autoLevel, "envelopePower")
        assertTrue("the test programme must establish a held gain", heldGainDb < -0.5f)
        assertTrue("the programme envelope must be initialized", envelopePower > 0.0)
        assertTrue("the limiter must have active delay", chain.lookaheadLatencySamples > 0)
        assertTrue("metering must contain the preceding programme", chain.readMeteringSnapshot().outputPeakL > 0f)
        assertTrue("the stereo RMS event snapshot must contain the preceding programme",
            StereoRmsEvents.readLatest().leftPeak > 0f)

        chain.flushForSeek()

        assertEquals(heldGainDb, autoLevel.currentGainDb, 0f)
        assertEquals(envelopePower, doubleField(autoLevel, "envelopePower"), 0.0)
        assertEquals(0, intField(autoLevel, "rmsWindowFrameCount"))
        assertEquals(0, chain.lookaheadLatencySamples)
        val clearedMeters = chain.readMeteringSnapshot()
        assertEquals(0f, clearedMeters.inputPeakL, 0f)
        assertEquals(0f, clearedMeters.outputPeakL, 0f)
        assertEquals(0f, clearedMeters.limiterGainReductionDb, 0f)
        assertEquals(0f, clearedMeters.agcGainDb, 0f)
        assertEquals(0f, StereoRmsEvents.readLatest().leftPeak, 0f)
    }

    private fun doubleField(target: Any, name: String): Double =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }.getDouble(target)

    private fun intField(target: Any, name: String): Int =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }.getInt(target)

    private fun advancedStage(chain: DspChain, name: String): Any? =
        chain.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(chain)
}

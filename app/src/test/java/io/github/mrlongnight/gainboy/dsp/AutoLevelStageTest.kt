package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.AutoLevelSettings
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.stages.AutoLevelStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

class AutoLevelStageTest {
    @Test
    fun quietMaterialReceivesBoundedFullBandBoost() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(48_000) { 0.025f }
        val right = FloatArray(48_000) { 0.025f }

        stage.processBlock(left, right, left.size, DspSettings())

        assertTrue("quiet source should be raised", rms(left) > 0.025f)
        assertTrue("boost must obey its configured ceiling", stage.currentGainDb <= 12f)
        assertTrue(stage.currentGainDb > 0f)
        assertArrayRatio(left, right, 1f)
    }

    @Test
    fun loudMaterialIsReducedWithoutChangingStereoBalance() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(96_000) { 0.6f }
        val right = FloatArray(96_000) { 0.3f }

        stage.processBlock(left, right, left.size, DspSettings())

        assertTrue("loud source should be attenuated toward the target", rms(left) < 0.6f)
        assertTrue(stage.currentGainDb < 0f)
        assertArrayRatio(left, right, 0.5f)
    }

    @Test
    fun monoInputUsesTheSameRmsReferenceAsStereo() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 1)
        val left = FloatArray(48_000) { 0.1f }
        val unusedRight = FloatArray(48_000)

        stage.processBlock(left, unusedRight, left.size, DspSettings())

        assertTrue("mono material at -20 dBFS RMS should be raised toward -15 dBFS", stage.currentGainDb > 0f)
    }

    @Test
    fun threeCalibrationLevelsConvergeToTheSameOutputRms() {
        val peakLevelsDb = floatArrayOf(-24f, -18f, -12f)
        val measuredRms = FloatArray(peakLevelsDb.size)

        var index = 0
        while (index < peakLevelsDb.size) {
            val stage = AutoLevelStage()
            stage.configure(48_000, 2)
            val peak = Math.pow(10.0, peakLevelsDb[index] / 20.0).toFloat()
            val blockFrames = 480
            val left = FloatArray(blockFrames)
            val right = FloatArray(blockFrames)
            var measuredPower = 0.0
            var measuredSamples = 0
            var block = 0
            while (block < 3_000) {
                val firstFrame = block * blockFrames
                var frame = 0
                while (frame < blockFrames) {
                    val sample = (peak * kotlin.math.sin(
                        2.0 * Math.PI * 1_000.0 * (firstFrame + frame) / 48_000.0
                    )).toFloat()
                    left[frame] = sample
                    right[frame] = sample
                    frame++
                }

                stage.processBlock(left, right, blockFrames, DspSettings())
                if (block >= 2_900) {
                    frame = 0
                    while (frame < blockFrames) {
                        measuredPower += left[frame].toDouble() * left[frame]
                        frame++
                    }
                    measuredSamples += blockFrames
                }
                block++
            }
            measuredRms[index] = sqrt(measuredPower / measuredSamples).toFloat()
            index++
        }

        assertTrue("quiet and loud calibration levels should match", kotlin.math.abs(measuredRms[0] - measuredRms[2]) < 0.002f)
        assertTrue("middle calibration level should match", kotlin.math.abs(measuredRms[1] - measuredRms[2]) < 0.002f)
    }

    @Test
    fun signalsBelowNoiseGateAreNotBoosted() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 1)
        val left = FloatArray(4_800) { 0.005f }
        val right = FloatArray(4_800)

        stage.processBlock(left, right, left.size, DspSettings())

        assertEquals(0f, stage.currentGainDb, 0f)
        assertEquals(0.005f, left[100], 1e-8f)
    }

    @Test
    fun disabledLevelerLeavesSamplesUnchanged() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = floatArrayOf(0.2f, -0.4f, 0.6f)
        val right = floatArrayOf(-0.1f, 0.2f, -0.3f)
        val expectedLeft = left.copyOf()
        val expectedRight = right.copyOf()

        stage.processBlock(
            left,
            right,
            left.size,
            DspSettings(autoLevel = AutoLevelSettings(enabled = false))
        )

        assertTrue(left.contentEquals(expectedLeft))
        assertTrue(right.contentEquals(expectedRight))
    }

    @Test
    fun fourSecondDjBreakDoesNotIncreaseAutomaticGain() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(480)
        val right = FloatArray(480)
        var firstFrame = 0

        repeat(200) {
            fillSine(left, 0.25f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }
        val beatOutputRms = rms(left)
        val heldGainDb = stage.currentGainDb

        repeat(400) {
            fillSine(left, 0.025f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }

        assertTrue(
            "A four-second DJ break must not cause an audible automatic gain increase",
            stage.currentGainDb <= heldGainDb + 0.25f
        )
        assertTrue(
            "The break must remain clearly quieter than the preceding beat",
            rms(left) < beatOutputRms * 0.2f
        )
    }

    @Test
    fun gradualDjBreakDoesNotAccumulateExtraBoostWhileProgrammeLevelFalls() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(480)
        val right = FloatArray(480)
        var firstFrame = 0

        repeat(200) {
            fillSine(left, 0.25f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }
        val beatGainDb = stage.currentGainDb

        repeat(300) { block ->
            val progress = block / 299.0
            val amplitude = (0.25 * Math.pow(10.0, -progress)).toFloat()
            fillSine(left, amplitude, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }

        assertTrue(
            "A gradual DJ break must not accumulate extra automatic boost over the preceding beat",
            stage.currentGainDb <= beatGainDb + 0.5f
        )
    }

    @Test
    fun sustainedQuietProgrammeAdaptsOnlyAfterHoldAndAtAControlledRate() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(480)
        val right = FloatArray(480)
        var firstFrame = 0

        repeat(200) {
            fillSine(left, 0.25f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }
        val beatGainDb = stage.currentGainDb

        repeat(210) {
            fillSine(left, 0.08f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }
        assertEquals(
            "The gain must remain frozen through the two-second low-level hold",
            beatGainDb,
            stage.currentGainDb,
            0.05f
        )

        repeat(2_800) {
            fillSine(left, 0.08f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }
        assertTrue(
            "A genuinely quieter programme should be followed slowly after the hold",
            stage.currentGainDb > beatGainDb + 0.5f
        )
        assertTrue(
            "Long-term adaptation must remain bounded and gradual",
            stage.currentGainDb < beatGainDb + 6f
        )
    }

    @Test
    fun zeroInputAfterMusicPreservesTheLastProgrammeGainAndRemainsSilent() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(480)
        val right = FloatArray(480)
        var firstFrame = 0

        repeat(200) {
            fillSine(left, 0.25f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }
        val heldGainDb = stage.currentGainDb

        repeat(400) {
            left.fill(0f)
            right.fill(0f)
            stage.processBlock(left, right, left.size, DspSettings())
        }

        assertEquals("Silence must not move the programme gain", heldGainDb, stage.currentGainDb, 0f)
        assertEquals(0f, rms(left), 0f)
        assertEquals(0f, rms(right), 0f)
    }

    @Test
    fun heldGainIsAppliedAcrossSilenceAndAtProgrammeReturn() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val left = FloatArray(480)
        val right = FloatArray(480)
        var lastLoudOutput = 0f

        repeat(300) {
            left.fill(0.6f)
            right.fill(0.6f)
            stage.processBlock(left, right, left.size, DspSettings())
            lastLoudOutput = left[left.lastIndex]
        }
        val heldGainDb = stage.currentGainDb
        assertTrue("The loud programme should establish a meaningful held gain", heldGainDb < -0.5f)

        repeat(200) {
            left.fill(0f)
            right.fill(0f)
            stage.processBlock(left, right, left.size, DspSettings())
        }
        assertEquals("Silence must not move the programme gain", heldGainDb, stage.currentGainDb, 0f)

        val resumedLeft = floatArrayOf(0.6f)
        val resumedRight = floatArrayOf(0.6f)
        stage.processBlock(resumedLeft, resumedRight, 1, DspSettings())

        val previousGainDb = 20f * log10(lastLoudOutput / 0.6f)
        val resumedGainDb = 20f * log10(resumedLeft[0] / 0.6f)
        assertTrue(
            "Returning loud audio must not jump more than 0.5 dB",
            abs(resumedGainDb - previousGainDb) <= 0.5f
        )
        assertEquals("The gain controller must remain frozen in the gate", heldGainDb, stage.currentGainDb, 0f)
    }

    @Test
    fun rollingWindowSumMatchesTheStoredFloatSamples() {
        val stage = AutoLevelStage()
        stage.configure(48_000, 2)
        val frameCount = 40_000
        val left = FloatArray(frameCount) { 0.1f }
        val right = FloatArray(frameCount) { 0.1f }

        stage.processBlock(left, right, frameCount, DspSettings())

        val powersField = AutoLevelStage::class.java.getDeclaredField("rmsWindowPower")
        powersField.isAccessible = true
        val storedPowers = powersField.get(stage) as FloatArray
        val sumField = AutoLevelStage::class.java.getDeclaredField("rmsWindowPowerSum")
        sumField.isAccessible = true
        val actualSum = sumField.getDouble(stage)
        var expectedSum = 0.0
        var index = 0
        while (index < storedPowers.size) {
            expectedSum += storedPowers[index].toDouble()
            index++
        }

        assertEquals("The rolling sum must use the exact Float values stored in its window", expectedSum, actualSum, 1e-9)
    }

    private fun fillSine(values: FloatArray, amplitude: Float, firstFrame: Int) {
        var index = 0
        while (index < values.size) {
            values[index] = (amplitude * kotlin.math.sin(
                2.0 * Math.PI * 1_000.0 * (firstFrame + index) / 48_000.0
            )).toFloat()
            index++
        }
    }

    private fun rms(values: FloatArray): Float {
        var sum = 0.0
        values.forEach { sum += it.toDouble() * it }
        return sqrt(sum / values.size).toFloat()
    }

    private fun assertArrayRatio(left: FloatArray, right: FloatArray, ratio: Float) {
        var i = 0
        while (i < left.size) {
            if (kotlin.math.abs(left[i]) > 1e-6f) {
                assertEquals(ratio, right[i] / left[i], 1e-4f)
            }
            i++
        }
    }
}

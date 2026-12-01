package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.AutoLevelSettings
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.stages.AutoLevelStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
            while (block < 1_200) {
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
                if (block >= 1_100) {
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
        val left = FloatArray(4_800) { 0.00001f }
        val right = FloatArray(4_800)

        stage.processBlock(left, right, left.size, DspSettings())

        assertEquals(0f, stage.currentGainDb, 0f)
        assertEquals(0.00001f, left[100], 1e-8f)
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
    fun abruptDjBreakHoldsTheLastGainInsteadOfBeingRaisedTowardTheTarget() {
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

        repeat(100) {
            fillSine(left, 0.025f, firstFrame)
            left.copyInto(right)
            stage.processBlock(left, right, left.size, DspSettings())
            firstFrame += left.size
        }

        assertEquals(
            "A sudden DJ break must freeze the last music gain instead of adding boost",
            heldGainDb,
            stage.currentGainDb,
            0.02f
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

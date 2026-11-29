package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.stages.LookaheadLimiterStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookaheadLimiterStageTest {
    @Test fun reportsEffectiveLookaheadLatencyAtConfiguredSampleRate() {
        val stage = LookaheadLimiterStage()
        stage.configure(48_000, 2)
        val block = FloatArray(1024)
        val settings = DspSettings(limiter = LookaheadLimiterSettings(lookaheadMs = 5f))
        stage.processBlock(block, block, block.size, settings)
        assertEquals(5_000L, stage.lookaheadLatencyUs)
    }

    @Test fun impulseNeverExceedsCeiling() {
        val stage = LookaheadLimiterStage()
        stage.configure(48000, 2)
        val left = FloatArray(2048)
        val right = FloatArray(2048)
        left[64] = 4f; right[64] = 4f
        val settings = DspSettings(limiter = LookaheadLimiterSettings(ceilingDbtp = -1f, lookaheadMs = 5f))
        stage.processBlock(left, right, left.size, settings)
        val ceiling = 10.0.pow(-1.0 / 20.0).toFloat() + 1e-6f
        assertTrue(left.all { it.isFinite() && kotlin.math.abs(it) <= ceiling })
        assertTrue(right.all { it.isFinite() && kotlin.math.abs(it) <= ceiling })
    }

    @Test fun transientKeepsItsWholeLookaheadWindowUnderGainReduction() {
        val stage = LookaheadLimiterStage()
        stage.configure(48_000, 2)
        val left = FloatArray(1_200) { 0.4f }
        val right = left.copyOf()
        left[500] = 2f
        right[500] = 2f
        val settings = DspSettings(
            limiter = LookaheadLimiterSettings(
                ceilingDbtp = -6f,
                lookaheadMs = 10f,
                releaseMs = 5f
            )
        )

        stage.processBlock(left, right, left.size, settings)

        // At output frame 750 the source frame is 270, still 230 frames before
        // the transient at 500 and therefore inside its 480-frame lookahead window.
        assertTrue("left pre-transient frame was not held under gain reduction: ${left[750]}", left[750] < 0.15f)
        assertTrue("right pre-transient frame was not held under gain reduction: ${right[750]}", right[750] < 0.15f)
    }

    private fun Double.pow(value: Double) = Math.pow(this, value)
}

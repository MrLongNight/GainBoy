package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.stages.LookaheadLimiterStage
import org.junit.Assert.assertTrue
import org.junit.Test

class LookaheadLimiterStageTest {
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

    private fun Double.pow(value: Double) = Math.pow(this, value)
}

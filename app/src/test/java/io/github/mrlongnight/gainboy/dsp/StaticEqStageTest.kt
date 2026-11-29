package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.StaticEqSettings
import io.github.mrlongnight.gainboy.dsp.stages.StaticEqStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class StaticEqStageTest {
    @Test fun flatEqKeepsSignalStable() {
        val stage = StaticEqStage()
        stage.configure(48000, 2)
        val left = FloatArray(512) { sin(2.0 * Math.PI * 440.0 * it / 48000.0).toFloat() }
        val right = left.copyOf()
        val settings = DspSettings(staticEq = StaticEqSettings(subBassShelfDb = 0f))
        stage.processBlock(left, right, left.size, settings)
        var error = 0f
        for (i in left.indices) error = maxOf(error, kotlin.math.abs(left[i] - right[i]))
        assertEquals(0f, error, 1e-6f)
        assertTrue(left.all { it.isFinite() })
    }
}

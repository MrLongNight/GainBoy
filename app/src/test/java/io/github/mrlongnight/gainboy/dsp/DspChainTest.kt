package io.github.mrlongnight.gainboy.dsp

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.model.SidechainAgcSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspChainTest {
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

    @Test fun completeDynamicPipelineProducesFiniteAudioAndMetering() {
        val chain = DspChain(DspSettings(dynamicBalancer = DynamicBalancerSettings(enabled = true), sidechainAgc = SidechainAgcSettings(enabled = true)))
        chain.configure(48000, 2)
        val left = FloatArray(8192) { (it % 97 - 48) / 100f }; val right = left.copyOf()
        chain.processBlock(left, right, left.size)
        assertTrue(left.all { it.isFinite() }); assertTrue(right.all { it.isFinite() })
        val snapshot = chain.readMeteringSnapshot()
        assertTrue(snapshot.fftBins.size == 64); assertTrue(snapshot.balancerGainsDb.size == 5)
    }
}
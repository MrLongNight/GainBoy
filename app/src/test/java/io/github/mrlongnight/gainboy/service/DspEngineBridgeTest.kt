package io.github.mrlongnight.gainboy.service

import io.github.mrlongnight.gainboy.dsp.DspChain
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.model.EqBand
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.model.StaticEqSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import java.lang.reflect.Modifier
import org.junit.Test

class DspEngineBridgeTest {
    @Test
    fun settingsAndChainAttachmentAreSerializedOutsideTheAudioCallback() {
        val methods = DspEngineBridge::class.java.declaredMethods
        val setSettings = methods.first { it.name == "setSettings" }
        val attachChain = methods.first { it.name.startsWith("attachChain") }

        assertTrue("setSettings must serialize bridge and chain publication",
            Modifier.isSynchronized(setSettings.modifiers))
        assertTrue("attachChain must serialize initial chain synchronization",
            Modifier.isSynchronized(attachChain.modifiers))
        assertTrue("DspChain.processBlock must remain lock-free",
            !Modifier.isSynchronized(DspChain::class.java.getDeclaredMethod(
                "processBlock",
                FloatArray::class.java,
                FloatArray::class.java,
                Int::class.javaPrimitiveType
            ).modifiers))
    }

    @Test
    fun attachCopiesCurrentSettingsAndMeteringStateAndReceivesLaterUpdates() {
        val initial = DspSettings(
            staticEq = StaticEqSettings(enabled = false),
            limiter = LookaheadLimiterSettings(enabled = false)
        )
        val chain = DspChain()

        DspEngineBridge.setSettings(initial)
        DspEngineBridge.setMeteringActive(true)
        chain.configure(48_000, 2)

        try {
            DspEngineBridge.attachChain(chain)
            assertEquals(initial, chain.currentSettings())

            val inputL = FloatArray(64) { 0.5f }
            val inputR = inputL.copyOf()
            chain.processBlock(inputL, inputR, inputL.size)
            val snapshot = DspEngineBridge.readMeteringSnapshot()
            assertEquals(0.5f, snapshot.outputPeakL, 0.01f)

            DspEngineBridge.setMeteringActive(false)
            chain.processBlock(FloatArray(64) { 1f }, FloatArray(64) { 1f }, 64)
            assertSame(snapshot, DspEngineBridge.readMeteringSnapshot())

            val updated = initial.copy(preGainDb = -3f)
            DspEngineBridge.setSettings(updated)
            assertEquals(updated, chain.currentSettings())
        } finally {
            DspEngineBridge.detachChain(chain)
            DspEngineBridge.setMeteringActive(false)
            DspEngineBridge.setSettings(DspSettings())
        }
    }
}

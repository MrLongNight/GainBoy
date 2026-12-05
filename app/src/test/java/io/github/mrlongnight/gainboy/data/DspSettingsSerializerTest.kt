package io.github.mrlongnight.gainboy.data

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.model.EqBand
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.model.SidechainAgcSettings
import io.github.mrlongnight.gainboy.dsp.model.StaticEqSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DspSettingsSerializerTest {
    @Test
    fun settingsRoundTripPreservesEveryRemainingField() {
        val settings = DspSettings(
            preGainDb = 4.5f,
            outputTrimDb = -3.25f,
            targetLufs = -9.5f,
            allowedLimiterGrDb = 2.5f,
            automaticTrimDb = 2.25f,
            staticEq = StaticEqSettings(
                enabled = false,
                subBassShelfDb = 2.5f,
                subBassShelfHz = 62f,
                bands = listOf(EqBand(90f, 3f, 1.2f, false), EqBand(720f, -2f, 0.8f, true))
            ),
            dynamicBalancer = DynamicBalancerSettings(
                enabled = true, targetDb = listOf(-2f, -1f, 0f, 1f, 2f),
                strength = 0.8f, attackMs = 80f, releaseMs = 700f,
                breakFreezeThresholdDb = -42f, bandKillFreezeThresholdDb = -28f
            ),
            sidechainAgc = SidechainAgcSettings(
                enabled = true, targetLufs = -14f, targetRmsDb = -17f,
                sidechainHpfHz = 180f, maxBoostDb = 8f, attackMs = 400f,
                releaseMs = 1800f, freezeThresholdDb = -52f
            ),
            advancedDspEnabled = true,
            limiter = LookaheadLimiterSettings(
                enabled = false, ceilingDbtp = -1.5f, driveDb = 2f,
                makeupDb = 1f, lookaheadMs = 4f, releaseMs = 95f
            )
        )

        assertEquals(settings, DspPresetSerializer.decodeSettings(DspPresetSerializer.encodeSettings(settings)))
    }

    @Test
    fun removedMasterBypassAndUnknownFutureFieldsAreIgnored() {
        val decoded = DspPresetSerializer.decodeSettings(
            """{"masterBypass":true,"preGainDb":2.0,"futureSetting":true}"""
        )

        assertEquals(2f, decoded.preGainDb, 0f)
        assertFalse(decoded.advancedDspEnabled)
        assertEquals(-8f, decoded.targetLufs, 0f)
        assertEquals(1f, decoded.allowedLimiterGrDb, 0f)
        assertEquals(0f, decoded.automaticTrimDb, 0f)
    }

    @Test
    fun corruptJsonFallsBackToDefaultsAndTrackUrisRemainTolerant() {
        assertEquals(DspSettings(), DspPresetSerializer.decodeSettings("{not-json"))
        assertTrue(DspPresetSerializer.decodeTrackUris("not-a-list").isEmpty())
    }
}

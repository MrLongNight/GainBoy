package io.github.mrlongnight.gainboy.data

import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import org.junit.Assert.assertEquals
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
            limiter = LookaheadLimiterSettings(
                enabled = false,
                ceilingDbtp = -1.5f,
                driveDb = 2f,
                makeupDb = 1f,
                lookaheadMs = 4f,
                releaseMs = 95f
            )
        )

        assertEquals(
            settings,
            DspPresetSerializer.decodeSettings(DspPresetSerializer.encodeSettings(settings))
        )
    }

    @Test
    fun removedMasterBypassAndAdvancedFieldsAreIgnored() {
        val decoded = DspPresetSerializer.decodeSettings(
            """{"masterBypass":true,"advancedDspEnabled":true,"staticEq":{"enabled":true},"dynamicBalancer":{},"sidechainAgc":{},"preGainDb":2.0,"futureSetting":true}"""
        )

        assertEquals(2f, decoded.preGainDb, 0f)
        assertEquals(-8f, decoded.targetLufs, 0f)
        assertEquals(1f, decoded.allowedLimiterGrDb, 0f)
        assertEquals(0f, decoded.automaticTrimDb, 0f)
        assertTrue(decoded.limiter.enabled)
    }

    @Test
    fun corruptJsonFallsBackToDefaultsAndTrackUrisRemainTolerant() {
        assertEquals(DspSettings(), DspPresetSerializer.decodeSettings("{not-json"))
        assertTrue(DspPresetSerializer.decodeTrackUris("not-a-list").isEmpty())
    }
}

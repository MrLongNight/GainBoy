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
    fun legacyRemovedDspFieldsAreIgnoredWhileTargetAndLimiterSurvive() {
        val decoded = DspPresetSerializer.decodeSettings(
            """{"masterBypass":true,"advancedDspEnabled":true,"autoLevel":{"enabled":true,"targetRmsDb":-10.0},"staticEq":{"enabled":true},"dynamicBalancer":{},"sidechainAgc":{},"preGainDb":2.0,"outputTrimDb":-3.25,"targetLufs":-10.0,"allowedLimiterGrDb":2.5,"automaticTrimDb":-3.0,"limiter":{"enabled":true,"ceilingDbtp":-1.2,"driveDb":2.0,"makeupDb":1.0,"lookaheadMs":7.5,"releaseMs":120.0},"futureSetting":true}"""
        )

        assertTrue(!DspPresetSerializer.encodeSettings(decoded).contains("\"preGainDb\""))
        assertEquals(-10f, decoded.targetLufs, 0f)
        assertEquals(2.5f, decoded.allowedLimiterGrDb, 0f)
        assertEquals(-3f, decoded.automaticTrimDb, 0f)
        assertTrue(decoded.limiter.enabled)
        assertEquals(-1.2f, decoded.limiter.ceilingDbtp, 0.001f)
        assertEquals(7.5f, decoded.limiter.lookaheadMs, 0f)
        assertEquals(2f, decoded.limiter.driveDb, 0f)
        assertEquals(1f, decoded.limiter.makeupDb, 0f)
        assertEquals(120f, decoded.limiter.releaseMs, 0f)
    }

    @Test
    fun corruptJsonFallsBackToDefaultsAndTrackUrisRemainTolerant() {
        assertEquals(DspSettings(), DspPresetSerializer.decodeSettings("{not-json"))
        assertTrue(DspPresetSerializer.decodeTrackUris("not-a-list").isEmpty())
    }
}

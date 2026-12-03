package io.github.mrlongnight.gainboy.data

import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.DspPresets
import io.github.mrlongnight.gainboy.dsp.model.DynamicBalancerSettings
import io.github.mrlongnight.gainboy.dsp.model.EqBand
import io.github.mrlongnight.gainboy.dsp.model.LookaheadLimiterSettings
import io.github.mrlongnight.gainboy.dsp.model.SidechainAgcSettings
import io.github.mrlongnight.gainboy.dsp.model.StaticEqSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DspPresetSerializerTest {
    @Test fun settingsRoundTripPreservesEveryField() {
        val settings = DspSettings(
            masterBypass = true,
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

    @Test fun customPresetsRoundTripWithoutBecomingFactoryPresets() {
        val custom = listOf(
            DspPreset("custom-night", "Night Session", DspSettings(preGainDb = 2.25f), factory = false),
            DspPreset("custom-vinyl", "Warm Vinyl", DspSettings(outputTrimDb = -1.5f), factory = false)
        )
        val decoded = DspPresetSerializer.decodePresets(DspPresetSerializer.encodePresets(custom))
        assertEquals(custom, decoded)
        assertTrue(decoded.none { it.factory })
    }

    @Test fun unknownFutureFieldsAreIgnored() {
        val decoded = DspPresetSerializer.decodeSettings("""{"preGainDb":2.0,"futureSetting":true}""")
        assertEquals(2f, decoded.preGainDb, 0f)
        assertFalse(decoded.masterBypass)
        assertFalse("Missing advanced opt-in fields default to off", decoded.advancedDspEnabled)
        assertEquals(-8f, decoded.targetLufs, 0f)
        assertEquals(1f, decoded.allowedLimiterGrDb, 0f)
        assertEquals(0f, decoded.automaticTrimDb, 0f)
    }

    @Test
    fun djSetMaxFactoryPresetUsesTheSpecifiedStaticGainAndLimiterValues() {
        val preset = DspPresets.all.single { it.id == "dj-set-max" }

        assertTrue(preset.factory)
        assertEquals("DJ-SET MAX", preset.name)
        assertEquals(-8f, preset.settings.targetLufs, 0f)
        assertEquals(1f, preset.settings.allowedLimiterGrDb, 0f)
        assertEquals(-1f, preset.settings.limiter.ceilingDbtp, 0f)
        assertEquals(10f, preset.settings.limiter.lookaheadMs, 0f)
        assertEquals(150f, preset.settings.limiter.releaseMs, 0f)
        assertFalse(preset.settings.staticEq.enabled)
        assertFalse(preset.settings.dynamicBalancer.enabled)
        assertFalse(preset.settings.sidechainAgc.enabled)
        assertFalse(preset.settings.advancedDspEnabled)
    }

    @Test fun corruptJsonFallsBackToDefaults() {
        assertEquals(DspSettings(), DspPresetSerializer.decodeSettings("{not-json"))
        assertTrue(DspPresetSerializer.decodePresets("[broken").isEmpty())
        assertTrue(DspPresetSerializer.decodeTrackUris("not-a-list").isEmpty())
    }
}
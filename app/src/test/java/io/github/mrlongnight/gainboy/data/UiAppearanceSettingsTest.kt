package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UiAppearanceSettingsTest {
    @Test
    fun defaultsStartInTheGameBoyColorAppearance() {
        assertEquals(
            UiAppearanceSettings(uiStyle = "RETRO_GBC", colorVariant = "GBC_TEAL"),
            UiAppearanceSettings()
        )
    }

    @Test
    fun bootAnimationAndSoundAreEnabledByDefault() {
        assertEquals(true, UiAppearanceSettings().bootAnimationEnabled)
        assertEquals(true, UiAppearanceSettings().bootSoundEnabled)
    }

    @Test
    fun bootPreferencesSurviveSerializationRoundTrip() {
        val settings = UiAppearanceSettings(
            uiStyle = "RETRO_GBC",
            colorVariant = "GBC_KIWI",
            bootAnimationEnabled = false,
            bootSoundEnabled = false
        )

        assertEquals(
            settings,
            DspPresetSerializer.decodeUiAppearanceSettings(
                DspPresetSerializer.encodeUiAppearanceSettings(settings)
            )
        )
    }

    @Test
    fun appearanceSettingsRoundTripPreservesBothStringFields() {
        val settings = UiAppearanceSettings(
            uiStyle = "RETRO_GBC",
            colorVariant = "GBC_BERRY"
        )

        val decoded = DspPresetSerializer.decodeUiAppearanceSettings(
            DspPresetSerializer.encodeUiAppearanceSettings(settings)
        )

        assertEquals(settings, decoded)
    }

    @Test
    fun missingFieldsUseDefaultsAndUnknownFutureFieldsAreIgnored() {
        val decoded = DspPresetSerializer.decodeUiAppearanceSettings(
            """{"uiStyle":"RETRO_GBC","futurePalette":true}"""
        )

        assertEquals("RETRO_GBC", decoded.uiStyle)
        assertEquals("GBC_TEAL", decoded.colorVariant)
        assertEquals(true, decoded.bootAnimationEnabled)
        assertEquals(true, decoded.bootSoundEnabled)
    }

    @Test
    fun corruptJsonFallsBackToGameBoyColorDefaults() {
        assertEquals(
            UiAppearanceSettings(),
            DspPresetSerializer.decodeUiAppearanceSettings("{broken-json")
        )
    }
}

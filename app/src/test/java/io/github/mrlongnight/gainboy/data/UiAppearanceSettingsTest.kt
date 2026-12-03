package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UiAppearanceSettingsTest {
    @Test
    fun defaultsPreserveTheCurrentModernDarkAppearance() {
        assertEquals(
            UiAppearanceSettings(uiStyle = "MODERN", colorVariant = "DARK"),
            UiAppearanceSettings()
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
        assertEquals("DARK", decoded.colorVariant)
    }

    @Test
    fun corruptJsonFallsBackToModernDarkDefaults() {
        assertEquals(
            UiAppearanceSettings(),
            DspPresetSerializer.decodeUiAppearanceSettings("{broken-json")
        )
    }
}

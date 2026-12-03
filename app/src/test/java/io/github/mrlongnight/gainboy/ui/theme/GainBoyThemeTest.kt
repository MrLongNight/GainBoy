package io.github.mrlongnight.gainboy.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GainBoyThemeTest {
    @Test
    fun modernDarkKeepsTheExistingGainBoyColorFoundation() {
        val palette = resolvePaletteTokens(UiStyle.MODERN, ColorVariant.DARK)

        assertEquals(0xFF14171B, palette.background)
        assertEquals(0xFF1E2228, palette.card)
        assertEquals(0xFF9BBC0F, palette.olive)
        assertFalse(palette.isLight)
        assertFalse(palette.isRetro)
    }

    @Test
    fun modernStyleOnlyAcceptsDarkOrLightVariants() {
        val palette = resolvePaletteTokens(UiStyle.MODERN, ColorVariant.GBC_BERRY)

        assertEquals(ColorVariant.DARK, normalizeColorVariant(UiStyle.MODERN, ColorVariant.GBC_BERRY))
        assertEquals(0xFF14171B, palette.background)
        assertTrue(resolvePaletteTokens(UiStyle.MODERN, ColorVariant.LIGHT).isLight)
    }

    @Test
    fun retroStyleFallsBackToTealWhenNoRetroPaletteWasSelected() {
        assertEquals(
            ColorVariant.GBC_TEAL,
            normalizeColorVariant(UiStyle.RETRO_GBC, ColorVariant.DARK)
        )
        assertTrue(resolvePaletteTokens(UiStyle.RETRO_GBC, ColorVariant.DARK).isRetro)
    }

    @Test
    fun allGameBoyColorPalettesHaveDistinctFoundationsAndAccents() {
        val teal = resolvePaletteTokens(UiStyle.RETRO_GBC, ColorVariant.GBC_TEAL)
        val berry = resolvePaletteTokens(UiStyle.RETRO_GBC, ColorVariant.GBC_BERRY)
        val kiwi = resolvePaletteTokens(UiStyle.RETRO_GBC, ColorVariant.GBC_KIWI)

        assertNotEquals(teal.background, berry.background)
        assertNotEquals(berry.background, kiwi.background)
        assertNotEquals(teal.olive, berry.olive)
        assertNotEquals(berry.olive, kiwi.olive)
    }
}

package io.github.mrlongnight.gainboy.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class GainBoyPalette(
    val background: Color,
    val card: Color,
    val outline: Color,
    val olive: Color,
    val play: Color,
    val amber: Color,
    val text: Color,
    val muted: Color,
    val highlight: Color,
    val shadow: Color
)

internal fun GainBoyPaletteTokens.toGainBoyPalette() = GainBoyPalette(
    background = Color(background),
    card = Color(card),
    outline = Color(outline),
    olive = Color(olive),
    play = Color(play),
    amber = Color(amber),
    text = Color(text),
    muted = Color(muted),
    highlight = Color(highlight),
    shadow = Color(shadow)
)

private val DefaultPalette = resolvePaletteTokens(UiStyle.RETRO_GBC, ColorVariant.GBC_TEAL)
    .toGainBoyPalette()

val LocalGainBoyPalette = staticCompositionLocalOf { DefaultPalette }
val LocalGainBoyUiStyle = staticCompositionLocalOf { UiStyle.RETRO_GBC }

object GainBoyColors {
    val Background: Color
        @Composable get() = LocalGainBoyPalette.current.background
    val Card: Color
        @Composable get() = LocalGainBoyPalette.current.card
    val Outline: Color
        @Composable get() = LocalGainBoyPalette.current.outline
    val Olive: Color
        @Composable get() = LocalGainBoyPalette.current.olive
    val Play: Color
        @Composable get() = LocalGainBoyPalette.current.play
    val Amber: Color
        @Composable get() = LocalGainBoyPalette.current.amber
    val Text: Color
        @Composable get() = LocalGainBoyPalette.current.text
    val Muted: Color
        @Composable get() = LocalGainBoyPalette.current.muted
    val Highlight: Color
        @Composable get() = LocalGainBoyPalette.current.highlight
    val Shadow: Color
        @Composable get() = LocalGainBoyPalette.current.shadow
}

@Composable
fun currentGainBoyPalette(): GainBoyPalette = LocalGainBoyPalette.current

@Composable
fun isRetroGbc(): Boolean = LocalGainBoyUiStyle.current == UiStyle.RETRO_GBC

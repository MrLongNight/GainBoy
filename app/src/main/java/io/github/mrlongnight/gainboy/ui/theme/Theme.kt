package io.github.mrlongnight.gainboy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun GainBoyTheme(
    uiStyle: UiStyle = UiStyle.MODERN,
    colorVariant: ColorVariant = ColorVariant.DARK,
    content: @Composable () -> Unit
) {
    val effectiveVariant = normalizeColorVariant(uiStyle, colorVariant)
    val tokens = resolvePaletteTokens(uiStyle, effectiveVariant)
    val palette = tokens.toGainBoyPalette()
    val scheme = if (tokens.isLight) {
        lightColorScheme(
            primary = palette.olive,
            onPrimary = palette.background,
            secondary = palette.amber,
            onSecondary = palette.background,
            tertiary = palette.play,
            background = palette.background,
            surface = palette.card,
            surfaceVariant = palette.outline,
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.muted,
            outline = palette.outline,
            error = palette.play
        )
    } else {
        darkColorScheme(
            primary = palette.olive,
            onPrimary = palette.background,
            secondary = palette.amber,
            onSecondary = palette.background,
            tertiary = palette.play,
            background = palette.background,
            surface = palette.card,
            surfaceVariant = palette.outline,
            onBackground = palette.text,
            onSurface = palette.text,
            onSurfaceVariant = palette.muted,
            outline = palette.outline,
            error = palette.play
        )
    }

    CompositionLocalProvider(
        LocalGainBoyPalette provides palette,
        LocalGainBoyUiStyle provides uiStyle
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = if (uiStyle == UiStyle.RETRO_GBC) {
                GainBoyRetroTypography
            } else {
                GainBoyTypography
            },
            content = content
        )
    }
}

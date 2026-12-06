package io.github.mrlongnight.gainboy.ui.theme

enum class UiStyle {
    MODERN,
    RETRO_GBC;

    companion object {
        fun fromStored(value: String): UiStyle =
            values().firstOrNull { it.name == value } ?: RETRO_GBC
    }
}

enum class ColorVariant {
    DARK,
    LIGHT,
    GBC_TEAL,
    GBC_BERRY,
    GBC_KIWI;

    companion object {
        fun fromStored(value: String): ColorVariant =
            values().firstOrNull { it.name == value } ?: GBC_TEAL
    }
}

/** Plain JVM palette tokens keep the design mapping independently testable. */
data class GainBoyPaletteTokens(
    val background: Long,
    val card: Long,
    val outline: Long,
    val olive: Long,
    val play: Long,
    val amber: Long,
    val text: Long,
    val muted: Long,
    val highlight: Long,
    val shadow: Long,
    val isLight: Boolean,
    val isRetro: Boolean
)

fun normalizeColorVariant(style: UiStyle, variant: ColorVariant): ColorVariant =
    when (style) {
        UiStyle.MODERN -> if (variant == ColorVariant.LIGHT) ColorVariant.LIGHT else ColorVariant.DARK
        UiStyle.RETRO_GBC -> when (variant) {
            ColorVariant.GBC_TEAL, ColorVariant.GBC_BERRY, ColorVariant.GBC_KIWI -> variant
            else -> ColorVariant.GBC_TEAL
        }
    }

fun resolvePaletteTokens(style: UiStyle, variant: ColorVariant): GainBoyPaletteTokens =
    when (normalizeColorVariant(style, variant)) {
        ColorVariant.DARK -> GainBoyPaletteTokens(
            background = 0xFF14171B,
            card = 0xFF1E2228,
            outline = 0xFF2E343E,
            olive = 0xFF9BBC0F,
            play = 0xFFD1345B,
            amber = 0xFFE0A42B,
            text = 0xFFF2F4F7,
            muted = 0xFF9AA3AE,
            highlight = 0xFF626D76,
            shadow = 0xFF080A0D,
            isLight = false,
            isRetro = false
        )
        ColorVariant.LIGHT -> GainBoyPaletteTokens(
            background = 0xFFF2F4F7,
            card = 0xFFFFFFFF,
            outline = 0xFFCCD3DC,
            olive = 0xFF5C7208,
            play = 0xFFC02E53,
            amber = 0xFF956300,
            text = 0xFF1A2027,
            muted = 0xFF66717E,
            highlight = 0xFFFFFFFF,
            shadow = 0xFFA8B1BC,
            isLight = true,
            isRetro = false
        )
        ColorVariant.GBC_TEAL -> GainBoyPaletteTokens(
            background = 0xFF071C21,
            card = 0xFF0D3038,
            outline = 0xFF1E515B,
            olive = 0xFF4DE1D2,
            play = 0xFFFF5FA2,
            amber = 0xFFFFD166,
            text = 0xFFE6FFF7,
            muted = 0xFF8CBDB5,
            highlight = 0xFF72FFF0,
            shadow = 0xFF031015,
            isLight = false,
            isRetro = true
        )
        ColorVariant.GBC_BERRY -> GainBoyPaletteTokens(
            background = 0xFF1D0B25,
            card = 0xFF35113F,
            outline = 0xFF65265F,
            olive = 0xFFFF72B6,
            play = 0xFFFF3C88,
            amber = 0xFFFFC766,
            text = 0xFFFFF0F7,
            muted = 0xFFC99BB6,
            highlight = 0xFFFFB4DB,
            shadow = 0xFF0D0411,
            isLight = false,
            isRetro = true
        )
        ColorVariant.GBC_KIWI -> GainBoyPaletteTokens(
            background = 0xFF111A09,
            card = 0xFF263411,
            outline = 0xFF4A5D20,
            olive = 0xFFB9F542,
            play = 0xFFE7D94A,
            amber = 0xFFF3E65E,
            text = 0xFFF0FFD9,
            muted = 0xFFB2C58A,
            highlight = 0xFFE6FF8A,
            shadow = 0xFF080D04,
            isLight = false,
            isRetro = true
        )
    }

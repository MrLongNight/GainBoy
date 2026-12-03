package io.github.mrlongnight.gainboy.data

import kotlinx.serialization.Serializable

/**
 * Persisted presentation preferences, intentionally separate from DSP settings and audio-thread state.
 *
 * Values are strings so older and newer app versions can safely exchange the JSON document.
 * Unknown keys are ignored by [DspPresetSerializer] and absent values keep these defaults.
 */
@Serializable
data class UiAppearanceSettings(
    val uiStyle: String = DEFAULT_UI_STYLE,
    val colorVariant: String = DEFAULT_COLOR_VARIANT,
    val bootAnimationEnabled: Boolean = true,
    val bootSoundEnabled: Boolean = true
) {
    companion object {
        const val DEFAULT_UI_STYLE = "RETRO_GBC"
        const val DEFAULT_COLOR_VARIANT = "GBC_TEAL"
    }
}

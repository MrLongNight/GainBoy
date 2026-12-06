package io.github.mrlongnight.gainboy.ui.state

import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.data.UiAppearanceSettings
import io.github.mrlongnight.gainboy.ui.theme.ColorVariant
import io.github.mrlongnight.gainboy.ui.theme.UiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Keeps presentation preferences live in the UI and persists each deliberate selection. */
class UiAppearanceController(
    private val repository: DspPreferencesRepository,
    private val scope: CoroutineScope
) {
    private val _settings = MutableStateFlow(UiAppearanceSettings())
    val settings: StateFlow<UiAppearanceSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            repository.uiAppearanceSettings.collect { stored ->
                _settings.value = stored
            }
        }
    }

    fun setStyle(style: UiStyle) {
        val currentVariant = ColorVariant.fromStored(_settings.value.colorVariant)
        val nextVariant = when (style) {
            UiStyle.MODERN -> if (currentVariant == ColorVariant.LIGHT) {
                ColorVariant.LIGHT
            } else {
                ColorVariant.DARK
            }
            UiStyle.RETRO_GBC -> when (currentVariant) {
                ColorVariant.GBC_TEAL, ColorVariant.GBC_BERRY, ColorVariant.GBC_KIWI -> currentVariant
                else -> ColorVariant.GBC_TEAL
            }
        }
        persist(_settings.value.copy(uiStyle = style.name, colorVariant = nextVariant.name))
    }

    fun setBootAnimationEnabled(enabled: Boolean) {
        persist(_settings.value.copy(bootAnimationEnabled = enabled))
    }

    fun setBootSoundEnabled(enabled: Boolean) {
        persist(_settings.value.copy(bootSoundEnabled = enabled))
    }

    fun setColorVariant(variant: ColorVariant) {
        val style = UiStyle.fromStored(_settings.value.uiStyle)
        val valid = when (style) {
            UiStyle.MODERN -> variant == ColorVariant.DARK || variant == ColorVariant.LIGHT
            UiStyle.RETRO_GBC -> variant == ColorVariant.GBC_TEAL ||
                variant == ColorVariant.GBC_BERRY || variant == ColorVariant.GBC_KIWI
        }
        if (valid) persist(_settings.value.copy(colorVariant = variant.name))
    }

    private fun persist(value: UiAppearanceSettings) {
        _settings.value = value
        scope.launch { repository.saveUiAppearanceSettings(value) }
    }
}

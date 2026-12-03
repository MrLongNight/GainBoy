package io.github.mrlongnight.gainboy.data

import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Centralized tolerant JSON boundary for all persisted user-owned settings. */
object DspPresetSerializer {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        // A stray null/invalid enum falls back to the property default instead of discarding all settings.
        coerceInputValues = true
        // Encoding must never throw on NaN/Infinity; the DSP sanitizes non-finite values itself.
        allowSpecialFloatingPointValues = true
    }

    fun encodeSettings(value: DspSettings): String = json.encodeToString(value)
    fun decodeSettings(raw: String): DspSettings =
        runCatching { json.decodeFromString<DspSettings>(raw) }.getOrDefault(DspSettings())

    fun encodeUiAppearanceSettings(value: UiAppearanceSettings): String = json.encodeToString(value)
    fun decodeUiAppearanceSettings(raw: String): UiAppearanceSettings =
        runCatching { json.decodeFromString<UiAppearanceSettings>(raw) }
            .getOrDefault(UiAppearanceSettings())

    fun encodePresets(value: List<DspPreset>): String = json.encodeToString(value)
    fun decodePresets(raw: String): List<DspPreset> =
        runCatching { json.decodeFromString<List<DspPreset>>(raw) }.getOrDefault(emptyList())

    fun encodeTrackUris(value: List<String>): String = json.encodeToString(value)
    fun decodeTrackUris(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}

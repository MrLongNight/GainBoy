package io.github.mrlongnight.gainboy.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** Stable keys for the persisted DSP configuration and player restore state. */
object DspPreferenceKeys {
    val dspSettings = stringPreferencesKey("dsp_settings_json")
    val uiAppearanceSettings = stringPreferencesKey("ui_appearance_json")
    val customPresets = stringPreferencesKey("custom_presets_json")
    val lastTrackUris = stringPreferencesKey("last_track_uris_json")
    val lastQueueIndex = intPreferencesKey("last_queue_index")
    val hiddenAudioUris = stringPreferencesKey("hidden_audio_uris_json")
    val waveformWindowSeconds = intPreferencesKey("waveform_window_seconds")
    val systemBoostEnabled = booleanPreferencesKey("system_boost_enabled")
    val systemBoostGainDb = floatPreferencesKey("system_boost_gain_db")
}

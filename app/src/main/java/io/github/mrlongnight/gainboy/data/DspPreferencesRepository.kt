package io.github.mrlongnight.gainboy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.gainBoyDataStore: DataStore<Preferences> by preferencesDataStore(name = "gainboy_preferences")

/** DataStore-backed settings repository with debounced writes for high-frequency sliders. */
@OptIn(FlowPreview::class)
class DspPreferencesRepository(context: Context) {
    private val store = context.applicationContext.gainBoyDataStore
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingSettings = MutableSharedFlow<DspSettings>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val preferences = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    val dspSettings = preferences.map { prefs ->
        prefs[DspPreferenceKeys.dspSettings]?.let(DspPresetSerializer::decodeSettings) ?: DspSettings()
    }
    val customPresets = preferences.map { prefs ->
        prefs[DspPreferenceKeys.customPresets]?.let(DspPresetSerializer::decodePresets) ?: emptyList()
    }
    val lastTrackUris = preferences.map { prefs ->
        prefs[DspPreferenceKeys.lastTrackUris]?.let(DspPresetSerializer::decodeTrackUris) ?: emptyList()
    }

    init {
        ioScope.launch {
            pendingSettings.debounce(SAVE_DEBOUNCE_MS).collect { saveSettings(it) }
        }
    }

    fun saveDspSettingsDebounced(value: DspSettings) {
        pendingSettings.tryEmit(value)
    }

    suspend fun saveCustomPresets(value: List<DspPreset>) {
        store.edit { it[DspPreferenceKeys.customPresets] = DspPresetSerializer.encodePresets(value) }
    }

    suspend fun saveLastTrackUris(value: List<String>) {
        store.edit { it[DspPreferenceKeys.lastTrackUris] = DspPresetSerializer.encodeTrackUris(value) }
    }

    fun close() {
        ioScope.cancel()
    }

    private suspend fun saveSettings(value: DspSettings) {
        store.edit { it[DspPreferenceKeys.dspSettings] = DspPresetSerializer.encodeSettings(value) }
    }

    private companion object {
        const val SAVE_DEBOUNCE_MS = 300L
    }
}
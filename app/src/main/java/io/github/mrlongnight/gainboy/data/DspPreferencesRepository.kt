package io.github.mrlongnight.gainboy.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.systemboost.SystemBoostPreferences
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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
    /** Latest settings that have not been written yet; flushed on close() so the last slider move is never lost. */
    @Volatile private var unsaved: DspSettings? = null
    @Volatile private var closed = false
    private var writerJob: Job? = null

    private val preferences = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    /** Stored user values are returned verbatim; DSP stages sanitize unsafe values at their boundary. */
    val dspSettings = preferences.map { prefs ->
        prefs[DspPreferenceKeys.dspSettings]?.let(DspPresetSerializer::decodeSettings) ?: DspSettings()
    }.distinctUntilChanged()
    val uiAppearanceSettings = preferences.map { prefs ->
        prefs[DspPreferenceKeys.uiAppearanceSettings]
            ?.let(DspPresetSerializer::decodeUiAppearanceSettings)
            ?: UiAppearanceSettings()
    }.distinctUntilChanged()
    val customPresets = preferences.map { prefs ->
        prefs[DspPreferenceKeys.customPresets]?.let(DspPresetSerializer::decodePresets) ?: emptyList()
    }.distinctUntilChanged()
    val lastTrackUris = preferences.map { prefs ->
        prefs[DspPreferenceKeys.lastTrackUris]?.let(DspPresetSerializer::decodeTrackUris) ?: emptyList()
    }.distinctUntilChanged()
    val lastQueueIndex = preferences.map { prefs ->
        (prefs[DspPreferenceKeys.lastQueueIndex] ?: 0).coerceAtLeast(0)
    }.distinctUntilChanged()
    val hiddenAudioUris = preferences.map { prefs ->
        prefs[DspPreferenceKeys.hiddenAudioUris]?.let(DspPresetSerializer::decodeTrackUris) ?: emptyList()
    }.distinctUntilChanged()
    val waveformWindowSeconds = preferences.map { prefs ->
        (prefs[DspPreferenceKeys.waveformWindowSeconds] ?: DEFAULT_WAVEFORM_WINDOW_SECONDS)
            .coerceIn(MIN_WAVEFORM_WINDOW_SECONDS, MAX_WAVEFORM_WINDOW_SECONDS)
    }.distinctUntilChanged()
    val systemBoostPreferences = preferences.map { prefs ->
        SystemBoostPreferences(
            enabled = prefs[DspPreferenceKeys.systemBoostEnabled] ?: false,
            gainDb = (prefs[DspPreferenceKeys.systemBoostGainDb] ?: SystemBoostPreferences.DEFAULT_GAIN_DB)
                .coerceIn(0f, 12f)
        )
    }.distinctUntilChanged()

    init {
        writerJob = ioScope.launch {
            pendingSettings.debounce(SAVE_DEBOUNCE_MS).collect { saveSettings(it) }
        }
    }

    fun saveDspSettingsDebounced(value: DspSettings) {
        if (closed) return
        unsaved = value
        pendingSettings.tryEmit(value)
    }

    suspend fun saveUiAppearanceSettings(value: UiAppearanceSettings) {
        safeEdit {
            it[DspPreferenceKeys.uiAppearanceSettings] =
                DspPresetSerializer.encodeUiAppearanceSettings(value)
        }
    }

    suspend fun saveCustomPresets(value: List<DspPreset>) {
        safeEdit { it[DspPreferenceKeys.customPresets] = DspPresetSerializer.encodePresets(value) }
    }

    /** Persist the queue and selected track atomically so startup can restore the same position. */
    suspend fun saveLastTrackUris(value: List<String>, currentIndex: Int = 0) {
        safeEdit {
            it[DspPreferenceKeys.lastTrackUris] = DspPresetSerializer.encodeTrackUris(value)
            it[DspPreferenceKeys.lastQueueIndex] = currentIndex.coerceIn(0, (value.size - 1).coerceAtLeast(0))
        }
    }

    suspend fun saveLastQueueIndex(value: Int) {
        safeEdit { it[DspPreferenceKeys.lastQueueIndex] = value.coerceAtLeast(0) }
    }

    suspend fun saveWaveformWindowSeconds(value: Int) {
        safeEdit {
            it[DspPreferenceKeys.waveformWindowSeconds] =
                value.coerceIn(MIN_WAVEFORM_WINDOW_SECONDS, MAX_WAVEFORM_WINDOW_SECONDS)
        }
    }

    suspend fun updateSystemBoostPreferences(value: SystemBoostPreferences) {
        val gainDb = (if (value.gainDb.isFinite()) value.gainDb else SystemBoostPreferences.DEFAULT_GAIN_DB)
            .coerceIn(0f, 12f)
        safeEdit {
            it[DspPreferenceKeys.systemBoostEnabled] = value.enabled
            it[DspPreferenceKeys.systemBoostGainDb] = gainDb
        }
    }

    suspend fun saveHiddenAudioUris(value: List<String>) {
        safeEdit { it[DspPreferenceKeys.hiddenAudioUris] = DspPresetSerializer.encodeTrackUris(value) }
    }

    /** Atomic append prevents rapid hide actions from overwriting one another. */
    suspend fun hideAudioUri(uri: String) {
        safeEdit { prefs ->
            val current = prefs[DspPreferenceKeys.hiddenAudioUris]
                ?.let(DspPresetSerializer::decodeTrackUris)
                ?: emptyList()
            if (uri !in current) {
                prefs[DspPreferenceKeys.hiddenAudioUris] = DspPresetSerializer.encodeTrackUris(current + uri)
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        val pending = unsaved
        writerJob?.cancel()
        ioScope.launch {
            if (pending != null) saveSettings(pending)
            ioScope.cancel()
        }
    }

    private suspend fun saveSettings(value: DspSettings) {
        val written = safeEdit { it[DspPreferenceKeys.dspSettings] = DspPresetSerializer.encodeSettings(value) }
        if (written && unsaved === value) unsaved = null
    }

    /** A failed write must neither crash the process nor terminate the debounced writer loop. */
    private suspend fun safeEdit(transform: (MutablePreferences) -> Unit): Boolean = try {
        store.edit { transform(it) }
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        false
    }

    private companion object {
        const val SAVE_DEBOUNCE_MS = 300L
        const val DEFAULT_WAVEFORM_WINDOW_SECONDS = 30
        const val MIN_WAVEFORM_WINDOW_SECONDS = 10
        const val MAX_WAVEFORM_WINDOW_SECONDS = 120
    }
}

package io.github.mrlongnight.gainboy.ui.state
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.dsp.SetAudioAnalyzer
import io.github.mrlongnight.gainboy.dsp.UnsupportedAudioFormatException
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspMeteringSnapshot
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import io.github.mrlongnight.gainboy.service.PlaybackService
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
/** Coordinates slow player state, persistence, Media3 transport, and a separate foreground meter loop. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DspPreferencesRepository(application)
    private val audioLibraryController = AudioLibraryController(application, viewModelScope)
    private val waveformController = WaveformController(application, viewModelScope)
    val audioLibraryState: StateFlow<AudioLibraryState> = audioLibraryController.state
    val waveformState: StateFlow<WaveformState> = waveformController.state
    val limiterLatencyUs: Long get() = DspEngineBridge.lookaheadLatencyUs()
    private var lastWaveformUri: String? = null
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
    private val meteringUiBuffers = arrayOf(DspMeteringSnapshot(), DspMeteringSnapshot())
    private var nextMeteringUiBuffer = 0
    private val _meteringState = MutableStateFlow<DspMetering>(DspMetering.EMPTY)
    val meteringState: StateFlow<DspMetering> = _meteringState.asStateFlow()
    private var controller: MediaController? = null
    private var cleared = false
    private var pendingItems: List<MediaItem> = emptyList()
    private var pendingStartIndex = 0
    private var meteringJob: Job? = null
    private var analysisJob: Job? = null
    private val savedQueueRestorePolicy = SavedQueueRestorePolicy()
    private var userSelectedQueue = false
    private val mainExecutor = Executor { Handler(Looper.getMainLooper()).post(it) }
    private val controllerFuture = MediaController.Builder(
        application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java))
    ).buildAsync()
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = updatePlayerUi()
    }
    init {
        DspEngineBridge.setSettings(_uiState.value.dspSettings)
        controllerFuture.addListener({
            if (!cleared) runCatching { controllerFuture.get() }.onSuccess { connected ->
                controller = connected
                connected.addListener(playerListener)
                if (pendingItems.isNotEmpty()) {
                    loadMediaItemsNow(pendingItems, pendingStartIndex)
                    pendingItems = emptyList()
                }
                updatePlayerUi()
            }
        }, mainExecutor)
        viewModelScope.launch {
            repository.dspSettings.collect { saved ->
                if (saved != _uiState.value.dspSettings) {
                    _uiState.update { it.copy(dspSettings = saved) }
                    DspEngineBridge.setSettings(saved)
                }
            }
        }
        viewModelScope.launch {
            repository.customPresets.collect { presets ->
                _uiState.update { it.copy(customPresets = presets) }
            }
        }
        viewModelScope.launch {
            repository.lastTrackUris.collect { savedUris ->
                if (!savedQueueRestorePolicy.shouldRestore(savedUris, userSelectedQueue)) return@collect
                val resolver = getApplication<Application>().contentResolver
                val restoredItems = withContext(Dispatchers.IO) {
                    savedUris.mapNotNull { raw ->
                        runCatching { Uri.parse(raw) }.getOrNull()?.let { uri ->
                            runCatching {
                                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching { uri.toGainBoyMediaItem(resolver) }.getOrNull()
                        }
                    }
                }
                if (!userSelectedQueue && restoredItems.isNotEmpty()) queueMediaItems(restoredItems, 0)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                updatePlayerUi()
                delay(250L)
            }
        }
    }
    fun playPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }
    fun seekTo(positionMs: Long) {
        val duration = _uiState.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = positionMs.coerceIn(0L, duration)
        controller?.seekTo(target)
        _uiState.update { it.copy(positionMs = target) }
    }
    fun playQueueItem(index: Int) {
        controller?.let { player ->
            if (index in 0 until player.mediaItemCount) {
                player.seekToDefaultPosition(index)
                player.play()
            }
        }
    }
    fun skipBack30Seconds() = seekBy(-30_000L)
    fun skipForward30Seconds() = seekBy(30_000L)
    fun previous() { controller?.seekToPreviousMediaItem() }
    fun next() { controller?.seekToNextMediaItem() }
    fun loadTracks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        userSelectedQueue = true
        val resolver = getApplication<Application>().contentResolver
        uris.forEach { uri ->
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        queueMediaItems(uris.map { it.toGainBoyMediaItem(resolver) }, 0)
        viewModelScope.launch { repository.saveLastTrackUris(uris.map { it.toString() }) }
    }
    fun refreshAudioLibrary() = audioLibraryController.refresh()
    fun openAudioFolder(path: String) = audioLibraryController.openFolder(path)
    fun showAllAudioTracks() = audioLibraryController.showAllTracks()
    fun showAudioFolders() = audioLibraryController.showFolders()
    fun playLibraryQueue(tracks: List<AudioLibraryTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        userSelectedQueue = true
        val items = tracks.map { it.toMediaItem() }
        queueMediaItems(items, startIndex.coerceIn(0, items.lastIndex))
        viewModelScope.launch { repository.saveLastTrackUris(tracks.map { it.uri.toString() }) }
    }
    fun updateDspSettings(value: DspSettings) {
        _uiState.update { it.copy(dspSettings = value) }
        DspEngineBridge.setSettings(value)
        repository.saveDspSettingsDebounced(value)
    }
    fun selectPreset(preset: DspPreset) = updateDspSettings(preset.settings)
    fun saveCustomPreset(preset: DspPreset) {
        viewModelScope.launch {
            val updated = _uiState.value.customPresets.filterNot { it.id == preset.id } + preset.copy(factory = false)
            repository.saveCustomPresets(updated)
        }
    }
    fun deleteCustomPreset(id: String) {
        viewModelScope.launch {
            repository.saveCustomPresets(_uiState.value.customPresets.filterNot { it.id == id })
        }
    }
    fun setActiveTab(tab: PlayerTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }
    fun analyzeCurrentTrack() {
        val uri = controller?.currentMediaItem?.localConfiguration?.uri
        if (uri == null) {
            _uiState.update { it.copy(analysisStatus = "Bitte zuerst einen Track laden", analysisResult = null) }
            return
        }
        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            _uiState.update { it.copy(analysisStatus = "Set-Analyse wird vorbereitet", analysisResult = null) }
            try {
                val result = SetAudioAnalyzer().analyze(getApplication(), uri) { completed, total ->
                    _uiState.update { it.copy(analysisStatus = "Analyse-Fenster " + completed + "/" + total) }
                }
                _uiState.update { it.copy(analysisStatus = "Analyse abgeschlossen", analysisResult = result) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(analysisStatus = "Analyse abgebrochen") }
            } catch (unsupported: UnsupportedAudioFormatException) {
                _uiState.update { it.copy(analysisStatus = unsupported.message ?: "Audioformat nicht unterstützt", analysisResult = null) }
            } catch (error: Exception) {
                _uiState.update { it.copy(analysisStatus = "Analyse fehlgeschlagen: " + (error.message ?: "Unbekannter Fehler"), analysisResult = null) }
            }
        }
    }
    fun cancelAnalysis() {
        analysisJob?.cancel()
        analysisJob = null
    }
    fun applyRecommendedTrim() {
        val trim = _uiState.value.analysisResult?.recommendedTrimDb ?: return
        val current = _uiState.value.dspSettings
        updateDspSettings(current.copy(preGainDb = (current.preGainDb + trim).coerceIn(-12f, 12f)))
        _uiState.update { it.copy(analysisStatus = "Empfohlener Trim angewendet") }
    }
    /** Call from Activity/Compose lifecycle; telemetry work stops completely when UI is backgrounded. */
    fun readMeteringSnapshot(): DspMetering = _meteringState.value
    fun setUiForeground(foreground: Boolean) {
        if (foreground) {
            DspEngineBridge.setMeteringActive(true)
            if (meteringJob?.isActive != true) {
                meteringJob = viewModelScope.launch {
                    while (isActive) {
                        val target = meteringUiBuffers[nextMeteringUiBuffer]
                        DspEngineBridge.copyMeteringSnapshotTo(target)
                        _meteringState.value = target
                        nextMeteringUiBuffer = nextMeteringUiBuffer xor 1
                        delay(METERING_INTERVAL_MS)
                    }
                }
            }
        } else {
            meteringJob?.cancel()
            meteringJob = null
            DspEngineBridge.setMeteringActive(false)
            _meteringState.value = DspMetering.EMPTY
            nextMeteringUiBuffer = 0
        }
    }
    override fun onCleared() {
        cleared = true
        analysisJob?.cancel()
        audioLibraryController.stop()
        waveformController.clear()
        setUiForeground(false)
        controller?.removeListener(playerListener)
        MediaController.releaseFuture(controllerFuture)
        controller = null
        repository.close()
        super.onCleared()
    }
    private fun seekBy(deltaMs: Long) {
        controller?.let { player ->
            val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
            player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, duration))
        }
    }
    private fun queueMediaItems(items: List<MediaItem>, startIndex: Int) {
        pendingItems = items
        pendingStartIndex = startIndex
        if (controller != null) {
            loadMediaItemsNow(items, startIndex)
            pendingItems = emptyList()
        }
    }
    private fun loadMediaItemsNow(items: List<MediaItem>, startIndex: Int) {
        controller?.setMediaItems(items, startIndex, 0L)
        controller?.prepare()
        updatePlayerUi()
    }
    private fun updatePlayerUi() {
        val player = controller ?: return
        val item = player.currentMediaItem
        val currentUri = item?.localConfiguration?.uri
        val uriKey = currentUri?.toString()
        if (uriKey != lastWaveformUri) {
            lastWaveformUri = uriKey
            waveformController.load(currentUri)
        }
        val duration = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        val queue = buildList {
            var index = 0
            while (index < player.mediaItemCount) {
                val queued = player.getMediaItemAt(index)
                add(QueueTrack(
                    mediaId = queued.mediaId,
                    title = queued.mediaMetadata.title?.toString() ?: queued.mediaId,
                    uri = queued.localConfiguration?.uri?.toString(),
                    durationMs = 0L
                ))
                index++
            }
        }
        _uiState.update {
            it.copy(
                trackTitle = item?.mediaMetadata?.title?.toString() ?: item?.mediaId ?: "No track selected",
                durationMs = duration,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                isPlaying = player.isPlaying,
                queueIndex = player.currentMediaItemIndex,
                queue = queue
            )
        }
    }
    private companion object {
        const val METERING_INTERVAL_MS = 16L
    }
}
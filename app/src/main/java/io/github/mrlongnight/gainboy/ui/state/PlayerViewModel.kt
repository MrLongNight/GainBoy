package io.github.mrlongnight.gainboy.ui.state
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import io.github.mrlongnight.gainboy.data.CalibrationToneFile
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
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
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
    private val meteringUiBuffers = arrayOf(DspMeteringSnapshot(), DspMeteringSnapshot())
    private var nextMeteringUiBuffer = 0
    private val _meteringState = MutableStateFlow<DspMetering>(DspMetering.EMPTY)
    val meteringState: StateFlow<DspMetering> = _meteringState.asStateFlow()
    private val setAnalysisController = SetAnalysisController(application, viewModelScope) { status, result ->
        _uiState.update { it.copy(analysisStatus = status, analysisResult = result) }
    }
    private var controller: MediaController? = null
    private var cleared = false
    private var pendingItems: List<MediaItem> = emptyList()
    private var pendingStartIndex = 0
    private var pendingAutoPlay = false
    private var calibrationToneUri: String? = null
    private var meteringJob: Job? = null
    private var importJob: Job? = null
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
                    if (pendingAutoPlay) connected.play()
                    pendingAutoPlay = false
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
            repository.hiddenAudioUris.collect { hiddenUris ->
                audioLibraryController.setHiddenTrackUris(hiddenUris.toSet())
            }
        }
        viewModelScope.launch {
            while (isActive) {
                updatePlayerUi()
                delay(250L)
            }
        }
    }
    fun playPause() = controller?.let { if (it.isPlaying) it.pause() else it.play() }
    fun analyzeCurrentSet() {
        setAnalysisController.analyze(controller?.currentMediaItem?.localConfiguration?.uri)
    }
    fun applyAnalysisTrim() {
        val trimDb = _uiState.value.analysisResult?.recommendedTrimDb ?: return
        val nextGain = (_uiState.value.dspSettings.preGainDb + trimDb).coerceIn(-12f, 12f)
        updateDspSettings(_uiState.value.dspSettings.copy(preGainDb = nextGain))
        _uiState.update { it.copy(analysisStatus = "Empfohlener Trim angewendet", analysisResult = null) }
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
        importJob?.cancel()
        importJob = viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val imported = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        uri to uri.toGainBoyMediaItem(resolver)
                    }.getOrNull()
                }
            }
            if (imported.isNotEmpty()) {
                queueMediaItems(imported.map { it.second }, 0)
                repository.saveLastTrackUris(imported.map { it.first.toString() })
            }
        }
    }
    fun refreshAudioPermission() {
        val app = getApplication<Application>()
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val granted = app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) audioLibraryController.refresh()
    }

    fun refreshAudioLibrary() = audioLibraryController.refresh()

    fun hideAudioTrack(track: AudioLibraryTrack) {
        viewModelScope.launch { repository.hideAudioUri(track.uri.toString()) }
    }

    fun playLibraryTrack(track: AudioLibraryTrack) {
        calibrationToneUri = null
        _uiState.update { it.copy(isCalibrationToneActive = false) }
        playSingleItem(track.toMediaItem())
    }

    fun playCalibrationTone() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { CalibrationToneFile.create(getApplication()) } }
                .onSuccess { uri ->
                    calibrationToneUri = uri.toString()
                    _uiState.update { it.copy(isCalibrationToneActive = true) }
                    playSingleItem(MediaItem.fromUri(uri))
                }
                .onFailure {
                    calibrationToneUri = null
                    _uiState.update { it.copy(isCalibrationToneActive = false) }
                }
        }
    }

    fun stopCalibrationTone() {
        if (!_uiState.value.isCalibrationToneActive) return
        controller?.clearMediaItems()
        calibrationToneUri = null
        _uiState.update { it.copy(isCalibrationToneActive = false) }
    }
    fun openAudioFolder(path: String) = audioLibraryController.openFolder(path)
    fun showAllAudioTracks() = audioLibraryController.showAllTracks()
    fun showAudioFolders() = audioLibraryController.showFolders()
    fun playLibraryQueue(tracks: List<AudioLibraryTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        importJob?.cancel()
        importJob = null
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
    fun setActiveTab(tab: PlayerTab) = _uiState.update { it.copy(activeTab = tab) }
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
        importJob?.cancel()
        importJob = null
        audioLibraryController.stop()
        waveformController.clear()
        setAnalysisController.clear()
        getApplication<Application>().cacheDir.resolve("gainboy-calibration.wav").delete()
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
    private fun playSingleItem(item: MediaItem) {
        pendingItems = listOf(item)
        pendingStartIndex = 0
        pendingAutoPlay = true
        controller?.let { player ->
            loadMediaItemsNow(listOf(item), 0)
            pendingItems = emptyList()
            pendingAutoPlay = false
            player.play()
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
        val currentUri = player.currentMediaItem?.localConfiguration?.uri
        setAnalysisController.onTrackChanged(currentUri)
        val uriKey = currentUri?.toString()
        if (_uiState.value.isCalibrationToneActive &&
            (uriKey != calibrationToneUri || player.playbackState == Player.STATE_ENDED)
        ) {
            val toneEnded = uriKey == calibrationToneUri && player.playbackState == Player.STATE_ENDED
            calibrationToneUri = null
            _uiState.update { it.copy(isCalibrationToneActive = false) }
            if (toneEnded) player.clearMediaItems()
        }
        _uiState.update { PlayerUiStateMapper.merge(it, player) }
    }
    private companion object {
        const val METERING_INTERVAL_MS = 16L
    }
}
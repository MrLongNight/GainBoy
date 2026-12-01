package io.github.mrlongnight.gainboy.ui.state
import android.app.Application
import android.content.*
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
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import io.github.mrlongnight.gainboy.service.PlaybackService
import java.util.concurrent.Executor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
/** Coordinates slow player state, persistence, Media3 transport, and a separate foreground meter loop. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DspPreferencesRepository(application)
    private val queueRestorePolicy = SavedQueueRestorePolicy()
    private var userSelectedQueue = false
    private val audioLibraryController = AudioLibraryController(application, viewModelScope)
    private val waveformController = WaveformController(application, viewModelScope)
    val audioLibraryState: StateFlow<AudioLibraryState> = audioLibraryController.state
    val waveformState: StateFlow<WaveformState> = waveformController.state
    val artworkState: StateFlow<ArtworkState> = waveformController.artworkState
    val limiterLatencyUs: Long get() = DspEngineBridge.lookaheadLatencyUs()
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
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
    private val calibrationController = CalibrationController(application, viewModelScope)
    private val meteringController = PlayerMeteringController(viewModelScope) { _meteringState.value = it }
    private var importJob: Job? = null
    private val mainExecutor = Executor { Handler(Looper.getMainLooper()).post(it) }
    private val controllerFuture = MediaController.Builder(
        application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java))
    ).buildAsync()
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = updatePlayerUi()

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_uiState.value.isCalibrationToneActive) return
            val index = controller?.currentMediaItemIndex ?: return
            viewModelScope.launch { repository.saveLastQueueIndex(index) }
        }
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
            val savedQueue = combine(repository.lastTrackUris, repository.lastQueueIndex) { uris, index ->
                uris to index
            }.first()
            val savedUris = savedQueue.first
            if (!queueRestorePolicy.shouldRestore(savedUris, userSelectedQueue)) return@launch

            val resolver = getApplication<Application>().contentResolver
            val restoredItems = withContext(Dispatchers.IO) {
                savedUris.mapNotNull { rawUri ->
                    runCatching {
                        val uri = Uri.parse(rawUri)
                        if (uri.scheme.isNullOrBlank()) null else uri to uri.toGainBoyMediaItem(resolver)
                    }.getOrNull()
                }
            }
            if (userSelectedQueue || restoredItems.isEmpty()) return@launch

            val selectedUri = savedUris.getOrNull(savedQueue.second)
            val selectedIndex = restoredItems.indexOfFirst { it.first.toString() == selectedUri }
                .takeIf { it >= 0 } ?: 0
            queueMediaItems(restoredItems.map { it.second }, selectedIndex)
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
                repository.saveLastTrackUris(imported.map { it.first.toString() }, currentIndex = 0)
            }
        }
    }
    fun onAudioPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) audioLibraryController.refresh()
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
    fun playCalibrationTone() {
        if (calibrationController.isRunning) return
        _uiState.update { it.copy(isCalibrationToneActive = true) }
        calibrationController.start(
            settings = _uiState.value.dspSettings,
            positionProvider = { controller?.currentPosition ?: 0L },
            isPlayingProvider = { controller?.isPlaying == true },
            meteringProvider = { _meteringState.value },
            onStarted = { uri, settings ->
                calibrationToneUri = uri.toString()
                _uiState.update { it.copy(dspSettings = settings) }
                playSingleItem(MediaItem.fromUri(uri))
            },
            onFailure = {
                calibrationToneUri = null
                _uiState.update { it.copy(isCalibrationToneActive = false) }
                updatePlayerUi()
            }
        )
    }
    fun stopCalibrationTone() {
        if (!calibrationController.isRunning && !_uiState.value.isCalibrationToneActive) return
        finishCalibrationSession()
        controller?.clearMediaItems()
    }
    private fun finishCalibrationSession() {
        calibrationToneUri = null
        val restore = calibrationController.finish()
        _uiState.update {
            it.copy(dspSettings = restore ?: it.dspSettings, isCalibrationToneActive = false)
        }
    }
    fun playLibraryQueue(tracks: List<AudioLibraryTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        userSelectedQueue = true
        importJob?.cancel()
        importJob = null
        val items = tracks.map { it.toMediaItem() }
        val selectedIndex = startIndex.coerceIn(0, items.lastIndex)
        queueMediaItems(items, selectedIndex)
        if (controller == null) pendingAutoPlay = true else controller?.play()
        viewModelScope.launch {
            repository.saveLastTrackUris(tracks.map { it.uri.toString() }, selectedIndex)
        }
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
    fun setUiForeground(foreground: Boolean) = meteringController.setForeground(foreground)
    override fun onCleared() {
        cleared = true
        importJob?.cancel()
        importJob = null
        audioLibraryController.stop()
        waveformController.clear()
        setAnalysisController.clear()
        finishCalibrationSession()
        getApplication<Application>().cacheDir.resolve(CalibrationToneFile.FILE_NAME).delete()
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
        val uriKey = currentUri?.toString()
        val preparingCalibration = _uiState.value.isCalibrationToneActive && calibrationToneUri == null
        if (calibrationToneUri != null && _uiState.value.isCalibrationToneActive &&
            (uriKey != calibrationToneUri || player.playbackState == Player.STATE_ENDED)
        ) {
            val toneEnded = uriKey == calibrationToneUri && player.playbackState == Player.STATE_ENDED
            finishCalibrationSession()
            if (toneEnded) player.clearMediaItems()
        }
        val isCalibrationTrack = _uiState.value.isCalibrationToneActive &&
            (preparingCalibration || uriKey == calibrationToneUri)
        waveformController.load(if (isCalibrationTrack) null else currentUri)
        setAnalysisController.onTrackChanged(
            if (isCalibrationTrack) null else currentUri,
            if (isCalibrationTrack) false else player.isPlaying
        )
        _uiState.update { PlayerUiStateMapper.merge(it, player) }
    }
}
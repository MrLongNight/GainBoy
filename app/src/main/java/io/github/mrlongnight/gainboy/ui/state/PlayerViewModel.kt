package io.github.mrlongnight.gainboy.ui.state
import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import io.github.mrlongnight.gainboy.service.PlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
@OptIn(markerClass = [UnstableApi::class]) class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DspPreferencesRepository(application)
    val uiAppearanceController = UiAppearanceController(repository, viewModelScope)
    private val audioLibraryController = AudioLibraryController(application, viewModelScope)
    private val waveformController = WaveformController(application, viewModelScope)
    val audioLibraryState: StateFlow<AudioLibraryState> = audioLibraryController.state
    val batchAnalysisController = SetAnalysisBatchController(application, viewModelScope)
    val waveformState: StateFlow<WaveformState> = waveformController.state
    val artworkState: StateFlow<ArtworkState> = waveformController.artworkState
    val limiterLatencyUs: Long
        get() = DspEngineBridge.lookaheadLatencyUs()
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()
    val systemBoostController = SystemBoostController(application, repository, viewModelScope, uiState)
    private val _meteringState = MutableStateFlow<DspMetering>(DspMetering.EMPTY)
    val meteringState: StateFlow<DspMetering> = _meteringState.asStateFlow()
    private var automaticTrimState = AutomaticTrimState()
    private val pipelinePlaybackLogger = PlaybackPipelineLogger(writeEvent = { event -> io.github.mrlongnight.gainboy.data.PipelineLog.record(application, event) })
    private val setAnalysisController = SetAnalysisController(application, viewModelScope) { trackUri, _, result ->
        pipelinePlaybackLogger.onTrackAnalysis(trackUri?.toString(), result)
        val trimDb = result?.let(::applyAutomaticAnalysisTrim) ?: 0f
        _uiState.update {
            it.copy(analysisStatus = formatSetAnalysisStatus(result, trimDb), analysisResult = result)
        }
    }
    private val pendingAnalysisBannerController = PendingAnalysisBannerController(
        application, viewModelScope, audioLibraryState, uiState, batchAnalysisController.state
    ) { count -> _uiState.update { it.copy(pendingAnalysisCount = count) } }
    private var controller: MediaController? = null
    private var cleared = false
    private var uiForeground = false
    private val uiPollingActive = MutableStateFlow(false)
    private var notificationPermissionResolved = false
    private var pendingItems: List<MediaItem> = emptyList()
    private var pendingStartIndex = 0
    private var pendingAutoPlay = false
    private val meteringController = PlayerMeteringController(viewModelScope) {
        _meteringState.value = it
    }
    private val mainExecutor = ContextCompat.getMainExecutor(application)
    private val controllerFuture = MediaController.Builder(
        application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java))
    ).buildAsync()
    private val queueController = PlayerQueueController(
        application,
        repository,
        viewModelScope,
        onQueueReady = { items, index, autoPlay ->
            queueMediaItems(items, index)
            if (autoPlay) {
                if (controller == null) {
                    pendingAutoPlay = true
                } else {
                    controller?.play()
                }
            }
        }
    )
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshUiPollingState(player.isPlaying)
            updatePlayerUi()
        }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) = pipelinePlaybackLogger.onPlayerError(controller?.currentMediaItem?.localConfiguration?.uri?.toString(), error)
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            queueController.persistCurrentIndex(controller?.currentMediaItemIndex ?: -1)
        }
    }
    init {
        DspEngineBridge.setSettings(_uiState.value.dspSettings)
        queueController.restoreSavedQueue()
        controllerFuture.addListener({
            if (!cleared) {
                runCatching { controllerFuture.get() }.onSuccess { connected ->
                    controller = connected
                    connected.addListener(playerListener)
                    refreshUiPollingState(connected.isPlaying)
                    if (pendingItems.isNotEmpty()) {
                        loadMediaItemsNow(pendingItems, pendingStartIndex)
                        pendingItems = emptyList()
                        if (pendingAutoPlay) {
                            connected.play()
                        }
                        pendingAutoPlay = false
                    }
                    updatePlayerUi()
                }
            }
        }, mainExecutor)
        viewModelScope.launch {
            val saved = repository.dspSettings.first()
            if (saved != _uiState.value.dspSettings) {
                _uiState.update { it.copy(dspSettings = saved) }
                DspEngineBridge.setSettings(engineSettings(saved))
            }
        }
        viewModelScope.launch {
            repository.customPresets.collect { presets ->
                _uiState.update { it.copy(customPresets = presets) }
            }
        }
        viewModelScope.launch {
            repository.waveformWindowSeconds.collect { seconds ->
                _uiState.update {
                    it.copy(waveformWindowDurationMs = seconds * 1_000L)
                }
            }
        }
        viewModelScope.launch {
            repository.hiddenAudioUris.collect { hiddenUris ->
                audioLibraryController.setHiddenTrackUris(hiddenUris.toSet())
            }
        }
        viewModelScope.launch {
            uiPollingActive.collectLatest { active ->
                if (active) {
                    while (true) {
                        updatePlayerUi()
                        delay(250L)
                    }
                }
            }
        }
    }
    fun playPause() = controller?.let { player ->
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }
    private fun applyAutomaticAnalysisTrim(result: SetAnalysisResult): Float {
        val trackUri = _uiState.value.currentTrackUri ?: return 0f
        val applied = automaticTrimState.applyAnalysis(trackUri, result, _uiState.value.dspSettings)
        if (applied != automaticTrimState) {
            automaticTrimState = applied
            DspEngineBridge.setSettings(engineSettings(_uiState.value.dspSettings))
        }
        return automaticTrimState.trimDb
    }
    private fun engineSettings(settings: DspSettings): DspSettings =
        settings.copy(automaticTrimDb = automaticTrimState.trimDb)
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
    fun loadTracks(uris: List<Uri>) = queueController.loadTracks(uris)
    fun onAudioPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            audioLibraryController.refresh()
            batchAnalysisController.startMissingOnlyAfterLibraryLoad(audioLibraryState)
        }
    }
    fun onNotificationPermissionRequestResolved() {
        if (notificationPermissionResolved) return
        notificationPermissionResolved = true
        updatePlayerUi()
    }
    fun refreshAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val granted = getApplication<Application>().checkSelfPermission(permission) ==
            PackageManager.PERMISSION_GRANTED
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            audioLibraryController.refresh()
            batchAnalysisController.startMissingOnlyAfterLibraryLoad(audioLibraryState)
        }
    }
    fun refreshAudioLibrary() = audioLibraryController.refresh()
    fun hideAudioTrack(track: AudioLibraryTrack) {
        viewModelScope.launch {
            repository.hideAudioUri(track.uri.toString())
        }
    }
    fun playLibraryQueue(tracks: List<AudioLibraryTrack>, startIndex: Int) =
        queueController.playLibraryQueue(tracks, startIndex)
    fun updateWaveformWindowDuration(seconds: Int) {
        val boundedSeconds = seconds.coerceIn(10, 120)
        _uiState.update { it.copy(waveformWindowDurationMs = boundedSeconds * 1_000L) }
        viewModelScope.launch {
            repository.saveWaveformWindowSeconds(boundedSeconds)
        }
    }
    fun updateDspSettings(value: DspSettings) {
        _uiState.update { it.copy(dspSettings = value) }
        automaticTrimState = automaticTrimState.applyAnalysis(_uiState.value, value)
        DspEngineBridge.setSettings(engineSettings(value))
        repository.saveDspSettingsDebounced(value)
    }
    fun selectPreset(preset: DspPreset) = updateDspSettings(preset.settings)
    fun saveCustomPreset(preset: DspPreset) {
        viewModelScope.launch {
            repository.saveCustomPresets(
                _uiState.value.customPresets
                    .filterNot { it.id == preset.id } + preset.copy(factory = false)
            )
        }
    }
    fun deleteCustomPreset(id: String) {
        viewModelScope.launch {
            repository.saveCustomPresets(
                _uiState.value.customPresets.filterNot { it.id == id }
            )
        }
    }
    fun dismissPendingAnalysisBanner() = pendingAnalysisBannerController.dismiss()
    fun setActiveTab(tab: PlayerTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }
    fun readMeteringSnapshot(): DspMetering = _meteringState.value
    fun setUiForeground(foreground: Boolean) {
        uiForeground = foreground
        refreshUiPollingState()
        meteringController.setForeground(foreground)
    }
    private fun refreshUiPollingState(isPlaying: Boolean = controller?.isPlaying == true) {
        uiPollingActive.value = uiForeground || isPlaying
    }
    override fun onCleared() {
        cleared = true
        queueController.clear()
        audioLibraryController.stop()
        waveformController.clear()
        setAnalysisController.clear()
        setUiForeground(false)
        controller?.removeListener(playerListener)
        MediaController.releaseFuture(controllerFuture)
        controller = null
        repository.close()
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
        val currentUri = player.currentMediaItem?.localConfiguration?.uri
        val uriKey = currentUri?.toString()
        val withoutPreviousTrackTrim = automaticTrimState.resetForTrack(uriKey)
        if (withoutPreviousTrackTrim != automaticTrimState) {
            automaticTrimState = withoutPreviousTrackTrim.also { DspEngineBridge.setSettings(engineSettings(_uiState.value.dspSettings)) }
        }
        val waveformDuration = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        waveformController.load(
            currentUri,
            waveformDuration,
            player.currentPosition,
            _uiState.value.waveformWindowDurationMs
        )
        setAnalysisController.onTrackChanged(currentUri)
        _uiState.update { PlayerUiStateMapper.merge(it, player) }
        pipelinePlaybackLogger.onPlaybackSnapshot(uriKey, automaticTrimState.trimDb, _uiState.value.dspSettings, player.isPlaying, uiForeground, _meteringState.value.limiterGainReductionDb, player.playbackState)
    }
}
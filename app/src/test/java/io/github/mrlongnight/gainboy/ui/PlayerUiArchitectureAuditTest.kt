package io.github.mrlongnight.gainboy.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerUiArchitectureAuditTest {
    @Test
    fun playerAndSettingsAreTheOnlyDestinationsAndSettingsIsReachable() {
        val root = projectRoot()
        val appRoot = source(root, "ui/screens/AppRoot.kt")
        val state = source(root, "ui/state/PlayerUiState.kt")
        val settings = source(root, "ui/screens/SettingsScreen.kt")
        val visualizer = source(root, "ui/screens/LiveVisualizerHeader.kt")

        assertTrue("The two main destinations are PLAYER and SETTINGS",
            appRoot.contains("PlayerTab.PLAYER") && appRoot.contains("PlayerTab.SETTINGS") &&
                state.contains("enum class PlayerTab { PLAYER, SETTINGS }"))
        assertTrue("Settings is a top-right action and the bottom navigation is removed",
            appRoot.contains("topBar =") &&
                appRoot.contains("TextButton(") &&
                appRoot.contains("\"EINSTELLUNGEN\"") &&
                appRoot.contains("\"ZURÜCK\"") &&
                appRoot.contains("Arrangement.End") &&
                !appRoot.contains("NavigationBar") &&
                !appRoot.contains("Text(\"MUSIK\")"))
        assertTrue("The Settings destination renders the actual SettingsScreen",
            appRoot.contains("SettingsScreen(state, viewModel)") &&
                appRoot.contains("PlayerScreen(state, viewModel)"))
        assertTrue("Settings expose presets, batch/set loudness controls, limiter, calibration and advanced DSP",
            settings.contains("PresetBar(state, viewModel)") &&
                settings.contains("MUSIKANALYSE") &&
                settings.contains("Ziel-Lautheit") &&
                settings.contains("Max. Limiter-Reduktion") &&
                settings.contains("LiveVisualizerHeader(viewModel)") &&
                settings.contains("LookaheadLimiterPanel(state, viewModel)") &&
                settings.contains("TESTTON-KALIBRIERUNG STARTEN") &&
                settings.contains("ERWEITERT (EXPERIMENTELL)"))
        assertTrue("The Settings live visualizer is implemented in its dedicated active component",
            visualizer.contains("fun LiveVisualizerHeader(viewModel: PlayerViewModel)") &&
                visualizer.contains("SpectrumVisualizer") &&
                visualizer.contains("DynamicBalancerMeter") &&
                visualizer.contains("OutputMeters"))
    }

    @Test
    fun settingsPersistAndApplyTheVisibleWaveformWindow() {
        val root = projectRoot()
        val settings = source(root, "ui/screens/SettingsScreen.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")
        val preferences = source(root, "data/DspPreferencesRepository.kt")
        val controller = source(root, "ui/state/WaveformController.kt")

        assertTrue("Settings expose a 10-to-120 second waveform window",
            settings.contains("Sichtbarer Bereich") && settings.contains("valueRange = 10f..120f"))
        assertTrue("The selected window is persisted and restored",
            viewModel.contains("updateWaveformWindowDuration") && preferences.contains("saveWaveformWindowSeconds") && preferences.contains("waveformWindowSeconds"))
        assertTrue("The waveform controller recalculates its detail window when the preference changes",
            controller.contains("requestedWindowDurationMs") && controller.contains("activeWindowDurationMs"))
    }

    @Test
    fun deckUsesAutomaticMediaStoreDiscoveryAndFiveButtonTransport() {
        val root = projectRoot()
        val player = source(root, "ui/screens/PlayerScreen.kt")
        val nowPlaying = source(root, "ui/screens/PlayerNowPlaying.kt")
        val library = source(root, "ui/screens/AudioLibraryPanel.kt")
        val repository = source(root, "data/AudioLibraryRepository.kt")
        val controller = source(root, "ui/state/AudioLibraryController.kt")

        assertTrue("The Deck combines now-playing and the automatically populated MediaStore library",
            player.contains("PlayerNowPlaying(") && player.contains("AudioLibraryPanel("))
        assertTrue("The normal music screen must not require manual file picking",
            !player.contains("OpenMultipleDocuments") &&
                !player.contains("DATEIEN / SET WÄHLEN"))
        assertTrue("The player no longer shows app branding or a library heading",
            !player.contains("Text(\"GAINBOY\")") && !library.contains("Text(\"BIBLIOTHEK\")"))
        assertTrue("Album artwork uses a capped adaptive side-by-side layout to reduce unused vertical space",
            nowPlaying.contains("BoxWithConstraints") &&
                nowPlaying.contains("maxWidth * 0.38f") &&
                nowPlaying.contains("144.dp") &&
                nowPlaying.contains("Modifier.size(coverSize)") &&
                nowPlaying.contains("ContentScale.Crop") &&
                nowPlaying.contains("RoundedCornerShape(0.dp)") &&
                !nowPlaying.contains("Modifier.fillMaxWidth().aspectRatio(1f)") &&
                !player.contains("padding(horizontal = 16.dp)") &&
                library.contains("Modifier.fillMaxWidth().padding(horizontal = 16.dp)"))
        assertTrue("Library rows load matching mini covers lazily and cache decoded artwork",
            library.contains("LibraryTrackArtwork(track, artworkRepository)") &&
                library.contains("produceState<Bitmap?>") &&
                library.contains("Modifier.size(56.dp)") &&
                source(root, "data/AudioArtworkRepository.kt").contains("LruCache"))
        assertTrue("The library queries the complete external audio collection",
            repository.contains("MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)") &&
                repository.contains("resolver.query(collection, projection, null, null, sort)"))
        assertTrue("The library refreshes automatically and observes storage changes",
            controller.contains("repository.loadTracks()") &&
                controller.contains("registerContentObserver") &&
                controller.contains("scheduleObservedRefresh()"))
        assertTrue("Transport exposes Prev, -30s, Play/Pause, +30s and Next",
            nowPlaying.contains("viewModel::previous") &&
                nowPlaying.contains("viewModel::skipBack30Seconds") &&
                nowPlaying.contains("viewModel::playPause") &&
                nowPlaying.contains("viewModel::skipForward30Seconds") &&
                nowPlaying.contains("viewModel::next"))
        assertTrue("The full track list is rendered in one scrolling surface",
            library.contains("LazyColumn") && library.contains("items(state.tracks"))
        assertTrue("Every track has a permanent hide eye action and duration",
            library.contains("VisibilityOff") && library.contains("Dauerhaft ausblenden") &&
                library.contains("formatTrackTime(track.durationMs)"))
        assertTrue("Current track is visually distinguished",
            library.contains("currentTrackUri") && library.contains("isCurrentTrack"))
    }

    @Test
    fun setAnalysisUsesCachedMeasurementsAndAutomaticallyAppliesStaticTrim() {
        val root = projectRoot()
        val player = source(root, "ui/screens/PlayerScreen.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")
        val controller = source(root, "ui/state/SetAnalysisController.kt")

        assertTrue("A cached analysis result is applied automatically",
            viewModel.contains("result?.let(::applyAutomaticAnalysisTrim)") &&
                viewModel.contains("private fun applyAutomaticAnalysisTrim(result: SetAnalysisResult): Float"))
        assertTrue("Static trim is calculated from cached raw values and current settings",
            viewModel.contains("automaticTrimState.applyAnalysis(trackUri, result, _uiState.value.dspSettings)") &&
                controller.contains("calculateStaticTrimDb"))
        assertTrue("The previous track's automatic trim is removed when the active track changes",
            viewModel.contains("automaticTrimState.resetForTrack(uriKey)") &&
                viewModel.contains("settings.copy(automaticTrimDb = automaticTrimState.trimDb)"))
        assertTrue("The player shows the formatted cache status without a manual apply action",
            player.contains("state.analysisStatus") &&
                !player.contains("analysisResult") &&
                !player.contains("applyAnalysisTrim"))
        assertTrue("The status reports integrated LUFS, peak, static gain or not analysed",
            controller.contains("Analysiert (") &&
                controller.contains("LUFS") &&
                controller.contains("Peak ") &&
                controller.contains("Gain ") &&
                controller.contains("Nicht analysiert"))
        assertTrue("Current-track lookup does not automatically start decoding",
            controller.contains("shouldLookupCache(uriKey, observedUriKey)") &&
                !controller.contains("SetAudioAnalyzer().analyze"))
    }

    @Test
    fun settingsKeepAutoLevelCalibrationAndAdvancedOptInReachable() {
        val settings = source(projectRoot(), "ui/screens/SettingsScreen.kt")

        assertTrue("Live Auto-Loudness controls are removed; static set target and limiter budget remain adjustable",
            !settings.contains("AUTO-LOUDNESS") &&
                settings.contains("Ziel-Lautheit") &&
                settings.contains("Max. Limiter-Reduktion"))
        assertTrue("The nine-tone calibration remains startable and stoppable",
            settings.contains("TESTTON-KALIBRIERUNG STARTEN") &&
                settings.contains("viewModel.playCalibrationTone()") &&
                settings.contains("viewModel.stopCalibrationTone()"))
        assertTrue("Advanced DSP remains behind a persisted global opt-in",
            settings.contains("ERWEITERT (EXPERIMENTELL)") &&
                settings.contains("advancedDspEnabled = enabled"))
        assertTrue("The installed app version and build number are visible in Settings",
            settings.contains("BuildConfig.VERSION_NAME") &&
                settings.contains("BuildConfig.VERSION_CODE"))
    }

    @Test
    fun settingsDynamicsExposeAllBreakFreezeAgcAndPresetParameters() {
        val root = projectRoot()
        val settings = source(root, "ui/screens/SettingsScreen.kt")
        val balancer = source(root, "ui/controls/DynamicBalancerPanel.kt")
        val agc = source(root, "ui/controls/SidechainAgcPanel.kt")
        val presetBar = source(root, "ui/controls/PresetBar.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")

        assertTrue("Settings compose both dynamics panels behind the advanced opt-in",
            settings.contains("if (settings.advancedDspEnabled)") &&
                settings.contains("DynamicBalancerPanel(state, viewModel)") &&
                settings.contains("SidechainAgcPanel(state, viewModel)"))
        assertTrue("The balancer exposes five target bands and its complete time/freeze controls",
            balancer.contains("BAND_NAMES = listOf(\"SUB\", \"LOW\", \"LOW-MID\", \"HIGH-MID\", \"HIGH\")") &&
                balancer.contains("targetDb") && balancer.contains("strength") &&
                balancer.contains("attackMs") && balancer.contains("releaseMs") &&
                balancer.contains("breakFreezeThresholdDb") &&
                balancer.contains("bandKillFreezeThresholdDb") &&
                balancer.contains("enabled = balancer.enabled"))
        assertTrue("The sidechain AGC exposes loudness, RMS, HPF, boost and freeze controls",
            agc.contains("targetLufs") && agc.contains("targetRmsDb") &&
                agc.contains("sidechainHpfHz") && agc.contains("maxBoostDb") &&
                agc.contains("attackMs") && agc.contains("releaseMs") &&
                agc.contains("freezeThresholdDb") && agc.contains("enabled = agc.enabled"))
        assertTrue("Every parameter update is published immediately and saved debounced",
            viewModel.contains("DspEngineBridge.setSettings(engineSettings(value))") &&
                viewModel.contains("repository.saveDspSettingsDebounced(value)"))
        assertTrue("Factory and custom presets are selectable, savable and deletable",
            presetBar.contains("state.factoryPresets+state.customPresets") &&
                presetBar.contains("viewModel.selectPreset(preset)") &&
                presetBar.contains("viewModel.saveCustomPreset") &&
                presetBar.contains("viewModel.deleteCustomPreset"))
    }

    @Test
    fun nowPlayingUsesEmbeddedArtworkInteractiveWaveformAndMediaTransport() {
        val root = projectRoot()
        val artwork = source(root, "data/AudioArtworkRepository.kt")
        val nowPlaying = source(root, "ui/screens/PlayerNowPlaying.kt")
        val waveform = source(root, "ui/state/WaveformController.kt")
        val planner = source(root, "data/AudioWaveformWindowPlanner.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")

        assertTrue("Waveform is placed below the artwork row and uses the full player width",
            nowPlaying.indexOf("WaveformStrip(") > nowPlaying.indexOf("val visibleStartMs") &&
                nowPlaying.indexOf("val visibleStartMs") > nowPlaying.indexOf("BoxWithConstraints") &&
                nowPlaying.contains("Modifier.fillMaxWidth().padding(horizontal = 14.dp)"))
        assertTrue("Waveform cursor and scrubbing use the excerpt bounds, not the complete set duration",
            nowPlaying.contains("progressForPosition") &&
                nowPlaying.contains("positionAtFraction") &&
                nowPlaying.contains("windowStartMs = visibleStartMs") &&
                nowPlaying.contains("windowEndMs = visibleEndMs"))
        assertTrue("Playback requests and decodes a bounded moving excerpt",
            waveform.contains("AudioWaveformWindowPlanner.playbackWindow") &&
                waveform.contains("windowStartUs = windowStartMs * 1_000L") &&
                waveform.contains("windowEndUs = windowEndMs * 1_000L") &&
                planner.contains("MAX_PLAYBACK_WINDOW_MS = 120_000L"))

        assertTrue("Artwork is extracted from local embedded metadata",
            artwork.contains("MediaMetadataRetriever") && artwork.contains("embeddedPicture"))
        assertTrue("Album art is displayed from the decoded bitmap",
            nowPlaying.contains("Image(") && nowPlaying.contains("artwork.bitmap"))
        assertTrue("Waveform supports tap and drag scrubbing",
            nowPlaying.contains("detectTapGestures") && nowPlaying.contains("detectHorizontalDragGestures"))
        assertTrue("Waveform shows played and remaining portions",
            nowPlaying.contains("palette.olive") && nowPlaying.contains("palette.outline"))
        assertTrue("Player exposes previous, play/pause and next",
            nowPlaying.contains("viewModel::previous") &&
                nowPlaying.contains("viewModel::playPause") &&
                nowPlaying.contains("viewModel::next"))
        assertTrue("Waveform and artwork load on selected-track changes",
            waveform.contains("artworkRepository.load") &&
                viewModel.contains("waveformController.load(") && viewModel.contains("_uiState.value.waveformWindowDurationMs"))
        assertTrue("Library playback queues visible tracks for transport navigation",
            viewModel.contains("playLibraryQueue(tracks: List<AudioLibraryTrack>, startIndex: Int)"))
    }

    @Test
    fun playerStereoMeterShowsNumericPeakAndDbfsScaleAlongsideRmsSegments() {
        val root = projectRoot()
        val meter = source(root, "ui/visualizer/OutputMeters.kt")
        val scale = source(root, "ui/visualizer/StereoMeterScale.kt")

        assertTrue("Stereo meter snapshots must be collected with lifecycle awareness",
            meter.contains("collectAsStateWithLifecycle") &&
                meter.contains("StereoRmsEvents.flow") &&
                meter.contains("StereoRmsEvents.readLatest()"))
        assertTrue("Both L and R channels render independent rows",
            meter.contains("label = \"L\"") && meter.contains("label = \"R\""))
        assertTrue("The display must use 24 RMS segments and a dBFS scale",
            scale.contains("SEGMENT_COUNT = 24") &&
                meter.contains("\"-54\"") && meter.contains("\"-36\"") &&
                meter.contains("\"-18\"") && meter.contains("\"-6\"") &&
                meter.contains("0"))
        assertTrue("The meter must show each channel's numeric output peak",
            meter.contains("MAX ") && meter.contains("dBFS") &&
                scale.contains("decibelsForAmplitude"))
        assertTrue("The meter must distinguish green, yellow and red zones",
            scale.contains("GREEN_SEGMENT_END = 18") && scale.contains("YELLOW_SEGMENT_END = 22") &&
                meter.contains("MeterZone.SAFE") && meter.contains("MeterZone.WARNING") &&
                meter.contains("MeterZone.CLIPPING"))
        assertTrue("Short-term LUFS and AGC gain are drawn from the provider snapshot",
            meter.contains("meteringProvider()") && meter.contains("shortTermLufs") &&
                meter.contains("agcGainDb") && meter.contains("\"LUFS\"") && meter.contains("\"AGC\""))
        assertTrue("Limiter gain reduction is rendered as a right-to-left bar",
            meter.contains("limiterGainReductionDb") && meter.contains("size.width - grWidth"))
    }

    @Test
    fun outputMeterUsesTheSharedStereoRmsMeterOnPlayerAndSettings() {
        val root = projectRoot()
        val meter = source(root, "ui/visualizer/OutputMeters.kt")
        val deck = source(root, "ui/screens/PlayerNowPlaying.kt")
        val settings = source(root, "ui/screens/SettingsScreen.kt")

        assertTrue("The output meter consumes the shared stereo RMS event stream",
            meter.contains("StereoRmsEvents.flow") &&
                meter.contains("collectAsStateWithLifecycle") &&
                meter.contains("StereoRmsEvents.readLatest()"))
        assertTrue("Every active output-meter screen supplies its provider for Canvas-only reads",
            deck.contains("meteringProvider = viewModel::readMeteringSnapshot") &&
                settings.contains("meteringProvider = viewModel::readMeteringSnapshot"))
        assertTrue("The output meter displays independent left and right RMS rows",
            meter.contains("label = \"L\"") && meter.contains("label = \"R\""))
    }

    @Test
    fun experimentalDspControlsAreHiddenUntilTheGlobalFeatureFlagIsEnabled() {
        val root = projectRoot()
        val settings = source(root, "ui/screens/SettingsScreen.kt")
        val model = source(root, "dsp/model/DspSettings.kt")

        assertTrue("The advanced feature flag defaults to disabled",
            model.contains("advancedDspEnabled: Boolean = false"))
        assertTrue("Settings expose one explicit experimental opt-in switch",
            settings.contains("ERWEITERT (EXPERIMENTELL)") &&
                settings.contains("settings.advancedDspEnabled") &&
                settings.contains("advancedDspEnabled = enabled"))
        assertTrue("The advanced panels are composed only inside the enabled branch",
            settings.contains("if (settings.advancedDspEnabled)") &&
                settings.contains("StaticEqPanel(state, viewModel)") &&
                settings.contains("DynamicBalancerPanel(state, viewModel)") &&
                settings.contains("SidechainAgcPanel(state, viewModel)"))
    }

    @Test
    fun savedQueueAndCompleteDspSettingsAreRestoredInsteadOfDiscarded() {
        val root = projectRoot()
        val preferences = source(root, "data/DspPreferencesRepository.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")
        val mapper = source(root, "ui/state/PlayerUiStateMapper.kt")
        val queueController = source(root, "ui/state/PlayerQueueController.kt")

        assertTrue("The ViewModel delegates startup restoration and queue operations",
            viewModel.contains("queueController.restoreSavedQueue()") &&
                viewModel.contains("queueController.loadTracks(uris)"))
        assertTrue("Startup restoration honors a one-shot user-selection policy",
            queueController.contains("SavedQueueRestorePolicy") &&
                queueController.contains("shouldRestore(") &&
                queueController.contains("repository.lastTrackUris"))
        assertTrue("The selected queue index is persisted and restored atomically",
            queueController.contains("repository.lastQueueIndex") &&
                queueController.contains("saveLastTrackUris") &&
                preferences.contains("lastQueueIndex"))
        assertTrue("The Media3 snapshot must expose its real queue and selected index",
            mapper.contains("player.mediaItemCount") &&
                mapper.contains("player.currentMediaItemIndex") &&
                mapper.contains("player.getMediaItemAt"))
        assertTrue("All DSP settings must be returned from DataStore without forced defaults",
            preferences.contains("prefs[DspPreferenceKeys.dspSettings]") &&
                !preferences.contains("preGainDb = 0f") &&
                !preferences.contains("outputTrimDb = 0f") &&
                !preferences.contains("autoLevel = stored.autoLevel.copy"))
    }


    @Test
    fun persistedDspSettingsOnlyInitializeTheViewModelAndDerivedFlowsSuppressDuplicates() {
        val root = projectRoot()
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")
        val preferences = source(root, "data/DspPreferencesRepository.kt")

        assertTrue("DataStore DSP settings must be read only for the initial load",
            viewModel.contains("repository.dspSettings.first()") &&
                !viewModel.contains("repository.dspSettings.collect"))
        assertTrue("All six derived preference flows must suppress duplicate values",
            Regex("""distinctUntilChanged\(\)""").findAll(preferences).count() >= 6)
    }

    @Test
    fun playerUiPollingRunsOnlyInForegroundOrWhilePlaying() {
        val viewModel = source(projectRoot(), "ui/state/PlayerViewModel.kt")

        assertTrue("The periodic player snapshot only runs inside an active foreground/playback collection",
            viewModel.contains("uiPollingActive.collectLatest") &&
                viewModel.contains("uiForeground || isPlaying") &&
                viewModel.contains("delay(250L)"))
        val listenerStart = viewModel.indexOf("override fun onEvents")
        val listenerEnd = viewModel.indexOf("override fun onMediaItemTransition", listenerStart)
        val listenerBody = if (listenerStart >= 0 && listenerEnd > listenerStart) {
            viewModel.substring(listenerStart, listenerEnd)
        } else {
            ""
        }
        assertTrue("Background changes still arrive through the Media3 listener",
            listenerBody.contains("refreshUiPollingState(player.isPlaying)") &&
                listenerBody.contains("updatePlayerUi()"))
    }

    @Test
    fun mediaControllerCallbacksUseTheContextCompatMainExecutor() {
        val viewModel = source(projectRoot(), "ui/state/PlayerViewModel.kt")

        assertTrue("MediaController callbacks must use the application main executor",
            viewModel.contains("ContextCompat.getMainExecutor(application)") &&
                !viewModel.contains("Handler(") &&
                !viewModel.contains("Looper.getMainLooper()"))
    }

    @Test
    fun playerViewModelRemainsBelowTheP3SourceSizeLimit() {
        val root = projectRoot()
        val viewModel = File(
            root,
            "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt"
        )
        assertTrue("PlayerViewModel must remain under the 400-line source limit", viewModel.readLines().size < 400)
    }

    private fun source(root: File, path: String): String =
        File(root, "app/src/main/java/io/github/mrlongnight/gainboy/$path").readText()

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "settings.gradle.kts").isFile && current.parentFile != null) {
            current = current.parentFile
        }
        check(File(current, "settings.gradle.kts").isFile)
        return current
    }
}

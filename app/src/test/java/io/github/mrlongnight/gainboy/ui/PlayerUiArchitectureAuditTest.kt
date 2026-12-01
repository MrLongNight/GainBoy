package io.github.mrlongnight.gainboy.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerUiArchitectureAuditTest {
    @Test
    fun deckAndRackAreTheOnlyDestinationsAndRackHostsTheMiniPlayer() {
        val root = projectRoot()
        val appRoot = source(root, "ui/screens/AppRoot.kt")
        val state = source(root, "ui/state/PlayerUiState.kt")
        val rack = source(root, "ui/screens/RackScreen.kt")
        val miniPlayer = source(root, "ui/screens/MiniPlayerBar.kt")

        assertTrue("The two main destinations are DECK and RACK",
            appRoot.contains("PlayerTab.DECK") && appRoot.contains("PlayerTab.RACK") &&
                state.contains("enum class PlayerTab { DECK, RACK }"))
        assertTrue("Navigation labels expose Deck and Rack, not Settings",
            appRoot.contains("Text(\"DECK\")") && appRoot.contains("Text(\"RACK\")") &&
                !appRoot.contains("Text(\"SETTINGS\")"))
        assertTrue("The Rack destination is reachable from the root",
            appRoot.contains("RackScreen(state, viewModel)"))
        assertTrue("Rack hosts a compact mini-player with transport controls",
            appRoot.contains("MiniPlayerBar(state, viewModel)") &&
                miniPlayer.contains("viewModel::previous") &&
                miniPlayer.contains("viewModel::playPause") &&
                miniPlayer.contains("viewModel::next"))
        assertTrue("Rack keeps presets, visualizer modes and all four DSP sections",
            rack.contains("PresetBar(state, viewModel)") &&
                rack.contains("VisualizerMode.SPEC") &&
                rack.contains("VisualizerMode.FIVE_BAND") &&
                rack.contains("VisualizerMode.OUT") &&
                rack.contains("RackSection.EQ") && rack.contains("RackSection.BAL") &&
                rack.contains("RackSection.AGC") && rack.contains("RackSection.LIM"))
    }

    @Test
    fun deckProvidesMultiFileSelectionAndFiveButtonTransport() {
        val root = projectRoot()
        val player = source(root, "ui/screens/PlayerScreen.kt")
        val nowPlaying = source(root, "ui/screens/PlayerNowPlaying.kt")
        val library = source(root, "ui/screens/AudioLibraryPanel.kt")

        assertTrue("The Deck combines now-playing and the direct MediaStore list",
            player.contains("PlayerNowPlaying(") && player.contains("AudioLibraryPanel("))
        assertTrue("The Deck supports importing multiple audio documents",
            player.contains("OpenMultipleDocuments") &&
                player.contains("filePicker.launch(arrayOf(\"audio/*\"))") &&
                player.contains("viewModel.loadTracks(uris)"))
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
    fun rackKeepsAutoLevelCalibrationAndAdvancedOptInReachable() {
        val root = projectRoot()
        val rack = source(root, "ui/screens/RackScreen.kt")
        val master = source(root, "ui/screens/MasterControlsPanel.kt")

        assertTrue("The Rack includes the master loudness and calibration controls",
            rack.contains("MasterControlsPanel(state, viewModel)"))
        assertTrue("Auto-Loudness and max boost remain directly adjustable",
            master.contains("AUTO-LOUDNESS") && master.contains("maxBoostDb"))
        assertTrue("The nine-tone calibration remains startable and stoppable",
            master.contains("TESTTON-KALIBRIERUNG STARTEN") &&
                master.contains("viewModel.playCalibrationTone()") &&
                master.contains("viewModel.stopCalibrationTone()"))
        assertTrue("Advanced DSP remains behind a persisted global opt-in",
            master.contains("ERWEITERT (EXPERIMENTELL)") &&
                master.contains("advancedDspEnabled = enabled"))
    }

    @Test
    fun rackDynamicsExposeAllBreakFreezeAgcAndPresetParameters() {
        val root = projectRoot()
        val rack = source(root, "ui/screens/RackScreen.kt")
        val balancer = source(root, "ui/controls/DynamicBalancerPanel.kt")
        val agc = source(root, "ui/controls/SidechainAgcPanel.kt")
        val presetBar = source(root, "ui/controls/PresetBar.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")

        assertTrue("Rack connects both dynamics panels to their section selectors",
            rack.contains("RackSection.BAL -> DynamicBalancerPanel(state, viewModel)") &&
                rack.contains("RackSection.AGC -> SidechainAgcPanel(state, viewModel)"))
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
            viewModel.contains("DspEngineBridge.setSettings(value)") &&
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
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")

        assertTrue("Artwork is extracted from local embedded metadata",
            artwork.contains("MediaMetadataRetriever") && artwork.contains("embeddedPicture"))
        assertTrue("Album art is displayed from the decoded bitmap",
            nowPlaying.contains("Image(") && nowPlaying.contains("artwork.bitmap"))
        assertTrue("Waveform supports tap and drag scrubbing",
            nowPlaying.contains("detectTapGestures") && nowPlaying.contains("detectHorizontalDragGestures"))
        assertTrue("Waveform shows played and remaining portions",
            nowPlaying.contains("GainBoyColors.Olive") && nowPlaying.contains("GainBoyColors.Outline"))
        assertTrue("Player exposes previous, play/pause and next",
            nowPlaying.contains("viewModel::previous") &&
                nowPlaying.contains("viewModel::playPause") &&
                nowPlaying.contains("viewModel::next"))
        assertTrue("Waveform and artwork load on selected-track changes",
            waveform.contains("artworkRepository.load") &&
                viewModel.contains("waveformController.load(if (isCalibrationTrack) null else currentUri)"))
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
        assertTrue("Legacy LUFS and AGC gain readouts must remain removed",
            !meter.contains("LUFS") && !meter.contains("GAIN dB"))
    }

    @Test
    fun outputMeterPublishesLufsAutoLevelAgcAndLimiterReductionFromCanvasOnly() {
        val root = projectRoot()
        val meter = source(root, "ui/visualizer/OutputMeters.kt")
        val deck = source(root, "ui/screens/PlayerNowPlaying.kt")
        val rack = source(root, "ui/screens/RackScreen.kt")
        val chain = source(root, "dsp/DspChain.kt")
        val metering = source(root, "dsp/model/DspMetering.kt")
        val tap = source(root, "dsp/stages/MeteringTapStage.kt")
        val calibration = source(root, "ui/state/CalibrationController.kt")

        assertTrue("Metering contracts distinguish Auto-Level gain from Sidechain-AGC gain",
            metering.contains("val autoLevelGainDb: Float") &&
                metering.contains("val agcGainDb: Float"))
        assertTrue("The DSP chain reports each stage's real gain independently",
            chain.contains("metering.setAutoLevelGainDb(autoLevel.currentGainDb)") &&
                chain.contains("metering.setAgcGainDb(if (current.advancedDspEnabled) agc?.currentGainDb ?: 0f)"))
        assertTrue("Meter snapshots carry LUFS, both gain values and limiter reduction",
            tap.contains("target.shortTermLufs") &&
                tap.contains("target.autoLevelGainDb") &&
                tap.contains("target.agcGainDb") &&
                tap.contains("target.limiterGainReductionDb"))
        assertTrue("Calibration measures Auto-Level gain rather than Sidechain-AGC gain",
            calibration.contains("meter.autoLevelGainDb"))
        assertTrue("OutputMeters receives a provider and reads its snapshot inside Canvas",
            meter.contains("meteringProvider: () -> DspMetering") &&
                meter.contains("val meter = meteringProvider()") &&
                meter.contains("meter.shortTermLufs") &&
                meter.contains("meter.autoLevelGainDb") &&
                meter.contains("meter.agcGainDb") &&
                meter.contains("meter.limiterGainReductionDb"))
        assertTrue("Draw-time readouts use preallocated character buffers, not string formatting",
            meter.contains("CharArray") && meter.contains("drawText(") &&
                !meter.contains("String.format("))
        assertTrue("Deck and Rack pass providers without collecting meter StateFlow",
            deck.contains("meteringProvider = viewModel::readMeteringSnapshot") &&
                rack.contains("OutputMeters(") &&
                rack.contains("meteringProvider = viewModel::readMeteringSnapshot") &&
                !deck.contains("meteringState") && !rack.contains("meteringState"))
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
    fun playerViewModelRemainsBelowTheP3SourceSizeLimit() {
        val root = projectRoot()
        val viewModel = File(
            root,
            "app/src/main/java/io/github/mrlongnight/gainboy/ui/state/PlayerViewModel.kt"
        )
        assertTrue("PlayerViewModel must remain under 280 lines", viewModel.readLines().size < 280)
    }

    private fun source(root: File, path: String): String =
        File(root, "app/src/main/java/io/github/mrlongnight/gainboy/$path").readText()

    private fun projectRoot(): File {
        var current = File(System.getProperty("user.dir")).canonicalFile
        while (!File(current, "AGENTS.md").isFile && current.parentFile != null) {
            current = current.parentFile
        }
        check(File(current, "AGENTS.md").isFile)
        return current
    }
}

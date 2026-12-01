package io.github.mrlongnight.gainboy.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerUiArchitectureAuditTest {
    @Test
    fun navigationAndPlayerContainOnlyPlayerSettingsAndDirectLibrary() {
        val root = projectRoot()
        val appRoot = source(root, "ui/screens/AppRoot.kt")
        val player = source(root, "ui/screens/PlayerScreen.kt")
        val library = source(root, "ui/screens/AudioLibraryPanel.kt")

        assertTrue("Player and Settings remain the only main destinations",
            appRoot.contains("PlayerTab.PLAYER") && appRoot.contains("PlayerTab.SETTINGS"))
        assertTrue("The destinations are labeled Player and Settings",
            appRoot.contains("Text(\"PLAYER\")") && appRoot.contains("Text(\"SETTINGS\")"))
        assertTrue("Deck and Rack are not navigable",
            !appRoot.contains("DECK") && !appRoot.contains("RACK"))
        assertTrue("The player combines now-playing and a direct MediaStore list",
            player.contains("PlayerNowPlaying(") && player.contains("AudioLibraryPanel("))
        assertTrue("The player must not show a Queue or file-picker CTA",
            !player.contains("QUEUE") && !player.contains("DATEIEN / SET WÄHLEN"))
        assertTrue("The full track list is rendered in one scrolling surface",
            library.contains("LazyColumn") && library.contains("items(state.tracks"))
        assertTrue("Every track has a permanent hide eye action",
            library.contains("VisibilityOff") && library.contains("Dauerhaft ausblenden"))
        assertTrue("Track rows display duration",
            library.contains("formatTrackTime(track.durationMs)"))
        assertTrue("Current track is visually distinguished",
            library.contains("currentTrackUri") && library.contains("isCurrentTrack"))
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

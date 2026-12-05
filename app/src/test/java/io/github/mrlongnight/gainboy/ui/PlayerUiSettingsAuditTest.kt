package io.github.mrlongnight.gainboy.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerUiSettingsAuditTest {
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
        assertTrue("Settings expose batch/set loudness controls, limiter and advanced DSP",
                settings.contains("MUSIKANALYSE") &&
                settings.contains("Ziel-Lautheit") &&
                settings.contains("Max. Limiter-Reduktion") &&
                settings.contains("LiveVisualizerHeader(viewModel)") &&
                settings.contains("LookaheadLimiterPanel(state, viewModel)") &&
                settings.contains("ERWEITERT (EXPERIMENTELL)") &&
                !settings.contains("TESTTON") &&
                !settings.contains("Akku-Optimierung"))
        assertTrue("The Settings live visualizer is implemented in its dedicated active component",
            visualizer.contains("fun LiveVisualizerHeader(viewModel: PlayerViewModel)") &&
                visualizer.contains("SpectrumVisualizer") &&
                visualizer.contains("DynamicBalancerMeter") &&
                visualizer.contains("OutputMeters"))
    }

    @Test
    fun settingsKeepAutoLevelAndAdvancedOptInReachable() {
        val settings = source(projectRoot(), "ui/screens/SettingsScreen.kt")

        assertTrue("Live Auto-Loudness controls are removed; static set target and limiter budget remain adjustable",
            !settings.contains("AUTO-LOUDNESS") &&
                settings.contains("Ziel-Lautheit") &&
                settings.contains("Max. Limiter-Reduktion"))
        assertTrue("Advanced DSP remains behind a persisted global opt-in",
            settings.contains("ERWEITERT (EXPERIMENTELL)") &&
                settings.contains("advancedDspEnabled = enabled"))
        assertTrue("The installed app version and build number are visible in Settings",
            settings.contains("BuildConfig.VERSION_NAME") &&
                settings.contains("BuildConfig.VERSION_CODE"))
    }

    @Test
    fun presetAndMasterBypassFeaturesAreAbsentFromTheAudioSettingsModel() {
        val root = projectRoot()
        val settings = source(root, "ui/screens/SettingsScreen.kt")
        val state = source(root, "ui/state/PlayerUiState.kt")
        val viewModel = source(root, "ui/state/PlayerViewModel.kt")
        val model = source(root, "dsp/model/DspSettings.kt")
        val chain = source(root, "dsp/DspChain.kt")
        val preferences = source(root, "data/DspPreferencesRepository.kt")
        val keys = source(root, "data/DspPreferenceKeys.kt")
        val serializer = source(root, "data/DspPresetSerializer.kt")

        assertFalse(settings.contains("PresetBar") || settings.contains("PRESETS & MASTER DSP"))
        assertFalse(state.contains("DspPreset") || state.contains("factoryPresets") || state.contains("customPresets"))
        assertFalse(viewModel.contains("DspPreset") || viewModel.contains("customPresets") || viewModel.contains("selectPreset"))
        assertFalse(model.contains("masterBypass"))
        assertFalse(chain.contains("masterBypass") || chain.contains("bypassed"))
        assertFalse(preferences.contains("import io.github.mrlongnight.gainboy.dsp.model.DspPreset") || preferences.contains("customPresets") || preferences.contains("saveCustomPresets"))
        assertFalse(keys.contains("customPresets"))
        assertFalse(serializer.contains("encodePresets") || serializer.contains("decodePresets"))
    }

    @Test
    fun settingsDynamicsExposeAllBreakFreezeAndAgcParameters() {
        val root = projectRoot()
        val settings = source(root, "ui/screens/SettingsScreen.kt")
        val balancer = source(root, "ui/controls/DynamicBalancerPanel.kt")
        val agc = source(root, "ui/controls/SidechainAgcPanel.kt")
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
    fun pipelineLogExportIsAvailableOnTheSystemTab() {
        val settings = source(projectRoot(), "ui/screens/SettingsScreen.kt")

        assertTrue("The system tab exposes the pipeline log export control",
            settings.contains("if (selectedTab == SettingsTab.SYSTEM)") &&
                settings.contains("title = \"PIPELINE-LOG\"") &&
                settings.contains("PipelineLogExportPanel()"))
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

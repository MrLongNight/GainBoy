package io.github.mrlongnight.gainboy.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mrlongnight.gainboy.BuildConfig
import io.github.mrlongnight.gainboy.ui.controls.AppearanceSettingsPanel
import io.github.mrlongnight.gainboy.ui.controls.DspModuleCard
import io.github.mrlongnight.gainboy.ui.controls.DynamicBalancerPanel
import io.github.mrlongnight.gainboy.ui.controls.GainBoySlider
import io.github.mrlongnight.gainboy.ui.controls.LookaheadLimiterPanel
import io.github.mrlongnight.gainboy.ui.controls.PresetBar
import io.github.mrlongnight.gainboy.ui.controls.PipelineLogExportPanel
import io.github.mrlongnight.gainboy.ui.controls.PrecisionSlider
import io.github.mrlongnight.gainboy.ui.controls.SidechainAgcPanel
import io.github.mrlongnight.gainboy.ui.controls.StaticEqPanel
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters
import io.github.mrlongnight.gainboy.ui.visualizer.RetroMetering
import io.github.mrlongnight.gainboy.ui.theme.isRetroGbc

@Composable
fun SettingsScreen(state: PlayerUiState, viewModel: PlayerViewModel) {
    val settings = state.dspSettings
    val batchState by viewModel.batchAnalysisController.state.collectAsState()
    val systemBoostState by viewModel.systemBoostController.state.collectAsState()
    val appearance by viewModel.uiAppearanceController.settings.collectAsState()
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableStateOf(SettingsTab.DISPLAY) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("EINSTELLUNGEN", color = GainBoyColors.Text, fontSize = 20.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingsTab.values().forEach { tab ->
                TactileChip(label = tab.label, active = selectedTab == tab,
                    onClick = { selectedTab = tab }, modifier = Modifier.weight(1f))
            }
        }
        if (selectedTab == SettingsTab.DISPLAY) {
        SettingsSection(
            title = "DARSTELLUNG / DESIGN",
            summary = "Modernes Design oder Game Boy Color Retro mit eigener Farbpalette"
        ) {
            AppearanceSettingsPanel(viewModel.uiAppearanceController)
        }

        SettingsSection(
            title = "STARTSEQUENZ",
            summary = "Farbige Game-Boy-Color-Animation mit Startmelodie und Deep-House-Intro",
            initiallyExpanded = true
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Start-Animation", color = GainBoyColors.Text)
                    Text("Logo-Intro plus 6,5-Sekunden-Game-Startbildschirm", color = GainBoyColors.Muted)
                }
                Switch(
                    checked = appearance.bootAnimationEnabled,
                    onCheckedChange = viewModel.uiAppearanceController::setBootAnimationEnabled
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Startsound & Deep-House-Track", color = GainBoyColors.Text)
                    Text("8-Bit-Logo-Fanfare plus Deep-House-/Techno-Soundtrack", color = GainBoyColors.Muted)
                }
                Switch(
                    checked = appearance.bootSoundEnabled,
                    onCheckedChange = viewModel.uiAppearanceController::setBootSoundEnabled
                )
            }
        }

        }
        if (selectedTab == SettingsTab.AUDIO) {
        SettingsSection(
            title = "PRESETS & MASTER DSP",
            summary = "Klangprofil wählen und Master-Verarbeitung schalten",
            initiallyExpanded = true
        ) {
            PresetBar(state, viewModel)
        }

        SettingsSection(
            title = "LAUTHEIT & LIMITER",
            summary = "Lautheitsziel, Begrenzung und Peak-Schutz",
            initiallyExpanded = true
        ) {
            Text(
                "Ein fester Gain pro Set wird aus den gespeicherten Analysewerten berechnet.",
                color = GainBoyColors.Muted
            )
            PrecisionSlider(
                label = "Ziel-Lautheit",
                value = settings.targetLufs,
                valueRange = -14f..-6f,
                unit = "LUFS",
                defaultValue = -8f
            ) { targetLufs ->
                viewModel.updateDspSettings(settings.copy(targetLufs = targetLufs))
            }
            PrecisionSlider(
                label = "Max. Limiter-Reduktion (0 = nie begrenzen)",
                value = settings.allowedLimiterGrDb,
                valueRange = 0f..6f,
                unit = "dB",
                defaultValue = 1f
            ) { allowedLimiterGrDb ->
                viewModel.updateDspSettings(settings.copy(allowedLimiterGrDb = allowedLimiterGrDb))
            }
            LookaheadLimiterPanel(state, viewModel)
        }

        }
        if (selectedTab == SettingsTab.ANALYSIS) {
        SettingsSection(
            title = "ANALYSE & ANZEIGE",
            summary = "Musikanalyse, Live-Meter, Visualizer und Wellenform"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MUSIKANALYSE", color = GainBoyColors.Olive)
                Text(
                    when {
                        batchState.isQueued -> "Analyse wartet auf den Hintergrundstart"
                        batchState.phase == "failed" -> "Analyse fehlgeschlagen"
                        batchState.phase == "cancelled" -> "Analyse abgebrochen"
                        batchState.isRunning && batchState.total == 0 -> "Bibliothek wird geprüft"
                        batchState.isRunning -> "Analyse läuft im Hintergrund"
                        batchState.failed > 0 && batchState.succeeded > 0 ->
                            "Teilweise abgeschlossen: ${batchState.succeeded} erfolgreich, ${batchState.failed} fehlgeschlagen"
                        batchState.failed > 0 -> "${batchState.failed} Sets konnten nicht analysiert werden"
                        !batchState.hasWork -> "Fehlende Analysen werden beim App-Start automatisch ergänzt"
                        batchState.total == 0 -> "Alle Sets aktuell"
                        else -> "${batchState.succeeded} von ${batchState.total} Sets erfolgreich analysiert"
                    },
                    color = GainBoyColors.Text
                )
                if (batchState.total > 0) {
                    Text(batchState.currentTitle, color = GainBoyColors.Muted)
                    Text(
                        "${batchState.completed}/${batchState.total} verarbeitet · " +
                            "${batchState.succeeded} erfolgreich · ${batchState.failed} fehlgeschlagen · ${batchState.percent}%",
                        color = GainBoyColors.Muted
                    )
                    LinearProgressIndicator(
                        progress = batchState.percent / 100f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                TactileChip(
                    "ALLE SETS NEU ANALYSIEREN",
                    active = true,
                    enabled = !batchState.isActive,
                    onClick = viewModel.batchAnalysisController::forceReanalysis
                )
                if (batchState.isActive) {
                    Text(
                        if (batchState.isQueued) "Analyse ist eingereiht" else "Läuft im Hintergrund weiter",
                        color = GainBoyColors.Muted
                    )
                    TactileChip(
                        "ABBRECHEN",
                        enabled = batchState.isActive,
                        onClick = viewModel.batchAnalysisController::cancel
                    )
                }
                TextButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                ) {
                    Text("Akku-Optimierung")
                }
            }

            LiveVisualizerHeader(viewModel)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("WELLENFORM", color = GainBoyColors.Olive)
                Text(
                    "Sichtbarer Bereich: ${state.waveformWindowDurationMs / 1_000L} Sekunden",
                    color = GainBoyColors.Text
                )
                GainBoySlider(
                    value = (state.waveformWindowDurationMs / 1_000L).toFloat().coerceIn(10f, 120f),
                    onValueChange = { viewModel.updateWaveformWindowDuration((it / 5f).toInt() * 5) },
                    valueRange = 10f..120f,
                    steps = 21
                )
                Text("10 s = Detailansicht · 120 s = größerer Überblick", color = GainBoyColors.Muted)
            }
        }

        }
        if (selectedTab == SettingsTab.SYSTEM) {
        SettingsSection(
            title = "KOPFHÖRER-VERSTÄRKUNG",
            summary = "Zusätzliche Lautstärke für die Kopfhörerausgabe (experimentell)"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Kopfhörer-Verstärkung", color = GainBoyColors.Text)
                Switch(
                    checked = systemBoostState.enabled,
                    onCheckedChange = viewModel.systemBoostController::setEnabled
                )
            }
            GainBoySlider(
                value = systemBoostState.gainDb,
                onValueChange = viewModel.systemBoostController::setGainDb,
                valueRange = 0f..12f,
                steps = 11,
                enabled = systemBoostState.enabled
            )
            Text("+${systemBoostState.gainDb.toInt()} dB", color = GainBoyColors.Muted)
            Text(systemBoostState.status, color = GainBoyColors.Muted)
            Text(
                "Experimentell – funktioniert nicht bei jedem Gerät/jeder App",
                color = GainBoyColors.Muted
            )
        }

        SettingsSection(
            title = "PIPELINE-LOG",
            summary = "Analyse- und Wiedergabeprotokoll teilen"
        ) {
            PipelineLogExportPanel()
        }

        SettingsSection(
            title = "KALIBRIERUNG & ERWEITERTE DSP",
            summary = "Referenzton und optionale Klangbearbeitung"
        ) {
            Text("TESTTON", color = GainBoyColors.Olive)
            Text(
                "Neun Referenztöne: −24, −18 und −12 dBFS jeweils bei 100 Hz, 1 kHz und 10 kHz. " +
                    "Jeder Ton dauert zwei Sekunden; statischer Set-Gain ist deaktiviert, Limiter steht auf −0,1 dBTP.",
                color = GainBoyColors.Muted
            )
            TactileChip(
                if (state.isCalibrationToneActive) "TESTTON STOPPEN" else "TESTTON-KALIBRIERUNG STARTEN",
                active = !state.isCalibrationToneActive,
                play = !state.isCalibrationToneActive,
                onClick = {
                    if (state.isCalibrationToneActive) viewModel.stopCalibrationTone()
                    else viewModel.playCalibrationTone()
                }
            )
            if (isRetroGbc()) {
                RetroMetering(
                    meteringProvider = viewModel::readMeteringSnapshot,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true
                )
            } else {
                OutputMeters(
                    meteringProvider = viewModel::readMeteringSnapshot,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true
                )
            }
            Text(
                "Gain-Anzeige und maximaler Ausgangspeak werden pro Kombination " +
                    "in gainboy-calibration-log.txt und im Logcat unter GainBoyCalibration protokolliert.",
                color = GainBoyColors.Muted
            )
            DspModuleCard(
                title = "ERWEITERT (EXPERIMENTELL)",
                enabled = settings.advancedDspEnabled,
                onEnabledChange = { enabled ->
                    viewModel.updateDspSettings(settings.copy(advancedDspEnabled = enabled))
                }
            ) {
                Text(
                    "Aktiviert optionale Klangbearbeitung. Standardmäßig bleiben diese Module vollständig inaktiv.",
                    color = GainBoyColors.Muted
                )
            }
            if (settings.advancedDspEnabled) {
                StaticEqPanel(state, viewModel)
                DynamicBalancerPanel(state, viewModel)
                SidechainAgcPanel(state, viewModel)
            }
        }

        }
        Text(
            "Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
            color = GainBoyColors.Muted
        )
    }
}

private enum class SettingsTab(val label: String) {
    DISPLAY("DESIGN"), AUDIO("AUDIO"), ANALYSIS("ANALYSE"), SYSTEM("SYSTEM")
}

@Composable
private fun SettingsSection(
    title: String,
    summary: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isRetroGbc()) 0.dp else 8.dp),
        border = BorderStroke(1.dp, GainBoyColors.Outline),
        colors = CardDefaults.cardColors(containerColor = GainBoyColors.Card)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (expanded) "Bereich einklappen" else "Bereich ausklappen"
                    ) { expanded = !expanded }
                    .heightIn(min = 68.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(title, color = GainBoyColors.Olive)
                    Text(summary, color = GainBoyColors.Muted)
                }
                Text(
                    if (expanded) "−" else "+",
                    color = GainBoyColors.Olive,
                    fontSize = 22.sp
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content
                )
            }
        }
    }
}

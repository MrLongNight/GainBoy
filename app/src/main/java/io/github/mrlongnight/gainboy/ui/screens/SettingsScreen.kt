package io.github.mrlongnight.gainboy.ui.screens

import io.github.mrlongnight.gainboy.BuildConfig
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.DspModuleCard
import io.github.mrlongnight.gainboy.ui.controls.LookaheadLimiterPanel
import io.github.mrlongnight.gainboy.ui.controls.PresetBar
import io.github.mrlongnight.gainboy.ui.controls.PrecisionSlider
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.controls.StaticEqPanel
import io.github.mrlongnight.gainboy.ui.controls.DynamicBalancerPanel
import io.github.mrlongnight.gainboy.ui.controls.SidechainAgcPanel
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters

@Composable
fun SettingsScreen(state: PlayerUiState, viewModel: PlayerViewModel) {
    val settings = state.dspSettings
    val leveler = settings.autoLevel

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("EINSTELLUNGEN", color = GainBoyColors.Olive)
        PresetBar(state, viewModel)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("SET-LOUDNESS", color = GainBoyColors.Olive)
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
        }
        LiveVisualizerHeader(viewModel)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("WELLENFORM", color = GainBoyColors.Olive)
            Text("Sichtbarer Bereich: ${state.waveformWindowDurationMs / 1_000L} Sekunden", color = GainBoyColors.Text)
            Slider(
                value = (state.waveformWindowDurationMs / 1_000L).toFloat().coerceIn(10f, 120f),
                onValueChange = { viewModel.updateWaveformWindowDuration((it / 5f).toInt() * 5) },
                valueRange = 10f..120f,
                steps = 21
            )
            Text("10 s = Detailansicht · 120 s = größerer Überblick", color = GainBoyColors.Muted)
        }
        DspModuleCard(
            title = "AUTO-LOUDNESS",
            enabled = leveler.enabled,
            onEnabledChange = {
                viewModel.updateDspSettings(settings.copy(autoLevel = leveler.copy(enabled = it)))
            }
        ) {
            Text(
                "Gleicht leise und laute Titel über die Gesamtlautstärke an. Kein EQ, keine Klangfärbung.",
                color = GainBoyColors.Muted
            )
            Text("Fester Zielwert: −15 dBFS RMS", color = GainBoyColors.Text)
            PrecisionSlider(
                label = "Maximale Anhebung",
                value = leveler.maxBoostDb,
                valueRange = 0f..18f,
                unit = "dB",
                defaultValue = 12f
            ) {
                viewModel.updateDspSettings(settings.copy(autoLevel = leveler.copy(maxBoostDb = it)))
            }
        }
        LookaheadLimiterPanel(state, viewModel)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("TESTTON", color = GainBoyColors.Olive)
            Text(
                "Neun Referenztöne: −24, −18 und −12 dBFS jeweils bei 100 Hz, 1 kHz und 10 kHz. " +
                    "Jeder Ton dauert zwei Sekunden; Auto-Loudness und Limiter (−0,1 dBTP) sind aktiv.",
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
            OutputMeters(
                meteringProvider = viewModel::readMeteringSnapshot,
                modifier = Modifier.fillMaxWidth(),
                compact = true
            )
            Text(
                "Durchschnittlicher und maximaler Auto-Loudness-Gain sowie der Ausgangspeak werden pro Kombination " +
                    "in gainboy-calibration-log.txt und im Logcat unter GainBoyCalibration protokolliert.",
                color = GainBoyColors.Muted
            )
        }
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
        Text(
            "Der Ausgangslimiter schützt vor digitalen Spitzen. Die automatische Pegelanpassung arbeitet während der Wiedergabe.",
            color = GainBoyColors.Muted
        )
        Text(
            "Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
            color = GainBoyColors.Muted
        )
    }
}

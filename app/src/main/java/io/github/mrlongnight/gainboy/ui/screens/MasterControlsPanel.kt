package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.DspModuleCard
import io.github.mrlongnight.gainboy.ui.controls.PrecisionSlider
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors

/** Master-level loudness, calibration and opt-in controls remain available from the Rack. */
@Composable
fun MasterControlsPanel(state: PlayerUiState, viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val settings = state.dspSettings
    val leveler = settings.autoLevel
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        DspModuleCard(
            title = "ERWEITERT (EXPERIMENTELL)",
            enabled = settings.advancedDspEnabled,
            onEnabledChange = { enabled ->
                viewModel.updateDspSettings(settings.copy(advancedDspEnabled = enabled))
            }
        ) {
            Text(
                "Schaltet die optionalen EQ- und Dynamikmodule frei. Standardmäßig bleiben sie inaktiv.",
                color = GainBoyColors.Muted
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("TESTTON-KALIBRIERUNG", color = GainBoyColors.Olive)
            Text(
                "Neun Referenztöne: −24, −18 und −12 dBFS bei 100 Hz, 1 kHz und 10 kHz.",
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
        }
    }
}

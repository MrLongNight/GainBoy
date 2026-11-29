package io.github.mrlongnight.gainboy.ui.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel

@Composable
fun SidechainAgcPanel(state: PlayerUiState, viewModel: PlayerViewModel) {
    val settings = state.dspSettings
    val agc = settings.sidechainAgc
    DspModuleCard(
        title = "SIDECHAIN AGC",
        enabled = agc.enabled,
        onEnabledChange = {
            viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(enabled = it)))
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrecisionSlider("Target Loudness", agc.targetLufs, -24f..-6f, "LUFS", -16f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(targetLufs = it)))
            }
            PrecisionSlider("Target RMS", agc.targetRmsDb, -36f..-6f, "dB", -18f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(targetRmsDb = it)))
            }
            PrecisionSlider("Sidechain Highpass", agc.sidechainHpfHz, 20f..500f, "Hz", 150f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(sidechainHpfHz = it)))
            }
            PrecisionSlider("Max Boost", agc.maxBoostDb, 0f..18f, "dB", 6f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(maxBoostDb = it)))
            }
            PrecisionSlider("Attack", agc.attackMs, 50f..3000f, "ms", 500f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(attackMs = it)))
            }
            PrecisionSlider("Release", agc.releaseMs, 100f..8000f, "ms", 2500f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(releaseMs = it)))
            }
            PrecisionSlider("Silence-Freeze", agc.freezeThresholdDb, -72f..-24f, "dB", -55f) {
                viewModel.updateDspSettings(settings.copy(sidechainAgc = agc.copy(freezeThresholdDb = it)))
            }
        }
    }
}
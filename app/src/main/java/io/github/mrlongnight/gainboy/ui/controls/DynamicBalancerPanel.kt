package io.github.mrlongnight.gainboy.ui.controls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel

private val BAND_NAMES = listOf("SUB", "LOW", "LOW-MID", "HIGH-MID", "HIGH")

@Composable
fun DynamicBalancerPanel(state: PlayerUiState, viewModel: PlayerViewModel) {
    val settings = state.dspSettings
    val balancer = settings.dynamicBalancer
    DspModuleCard(
        title = "DYNAMIC BALANCER",
        enabled = balancer.enabled,
        onEnabledChange = {
            viewModel.updateDspSettings(settings.copy(dynamicBalancer = balancer.copy(enabled = it)))
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("5-BAND TARGET CURVE")
            BAND_NAMES.forEachIndexed { index, name ->
                val target = balancer.targetDb.getOrElse(index) { 0f }
                PrecisionSlider(name, target, -12f..12f, "dB", 0f) { value ->
                    val updated = balancer.targetDb.toMutableList()
                    while (updated.size < BAND_NAMES.size) updated.add(0f)
                    updated[index] = value
                    viewModel.updateDspSettings(
                        settings.copy(dynamicBalancer = balancer.copy(targetDb = updated))
                    )
                }
            }
            PrecisionSlider("Strength", balancer.strength, 0f..1f, "", 0.35f) {
                viewModel.updateDspSettings(settings.copy(dynamicBalancer = balancer.copy(strength = it)))
            }
            PrecisionSlider("Attack", balancer.attackMs, 5f..2000f, "ms", 180f) {
                viewModel.updateDspSettings(settings.copy(dynamicBalancer = balancer.copy(attackMs = it)))
            }
            PrecisionSlider("Release", balancer.releaseMs, 20f..5000f, "ms", 900f) {
                viewModel.updateDspSettings(settings.copy(dynamicBalancer = balancer.copy(releaseMs = it)))
            }
            Text("DJ-BREAK-FREEZE")
            PrecisionSlider("Freeze-Schwelle", balancer.breakFreezeThresholdDb, -72f..-24f, "dB", -48f) {
                viewModel.updateDspSettings(
                    settings.copy(dynamicBalancer = balancer.copy(breakFreezeThresholdDb = it))
                )
            }
            Text("BAND-KILL-FREEZE")
            PrecisionSlider("Band-Kill-Schwelle", balancer.bandKillFreezeThresholdDb, -72f..-12f, "dB", -30f) {
                viewModel.updateDspSettings(
                    settings.copy(dynamicBalancer = balancer.copy(bandKillFreezeThresholdDb = it))
                )
            }
        }
    }
}
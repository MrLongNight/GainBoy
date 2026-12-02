package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.DynamicBalancerPanel
import io.github.mrlongnight.gainboy.ui.controls.LookaheadLimiterPanel
import io.github.mrlongnight.gainboy.ui.controls.PresetBar
import io.github.mrlongnight.gainboy.ui.controls.SidechainAgcPanel
import io.github.mrlongnight.gainboy.ui.controls.StaticEqPanel
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.visualizer.DynamicBalancerMeter
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters
import io.github.mrlongnight.gainboy.ui.visualizer.SpectrumVisualizer

private enum class RackSection { EQ, BAL, AGC, LIM }
private enum class VisualizerMode { SPEC, FIVE_BAND, OUT }

@Composable
fun RackScreen(state: PlayerUiState, viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    var section by remember { mutableStateOf(RackSection.EQ) }
    var visualizerMode by remember { mutableStateOf(VisualizerMode.SPEC) }
    var visualizerExpanded by remember { mutableStateOf(true) }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PresetBar(state, viewModel)
        MasterControlsPanel(state, viewModel)
        VisualizerCard(viewModel, visualizerMode, visualizerExpanded,
            onModeChange = { visualizerMode = it },
            onExpandedChange = { visualizerExpanded = it }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RackSection.entries.forEach { item ->
                TactileChip(item.name, active = section == item, onClick = { section = item })
            }
        }
        when (section) {
            RackSection.EQ -> StaticEqPanel(state, viewModel)
            RackSection.LIM -> LookaheadLimiterPanel(state, viewModel)
            RackSection.BAL -> DynamicBalancerPanel(state, viewModel)
            RackSection.AGC -> SidechainAgcPanel(state, viewModel)
        }
    }
}

@Composable
private fun VisualizerCard(
    viewModel: PlayerViewModel,
    mode: VisualizerMode,
    expanded: Boolean,
    onModeChange: (VisualizerMode) -> Unit,
    onExpandedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GainBoyColors.Card),
        border = BorderStroke(1.dp, GainBoyColors.Outline)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("LIVE VISUALIZER", color = GainBoyColors.Olive)
                Spacer(Modifier.weight(1f))
                TactileChip(if (expanded) "HIDE" else "SHOW", onClick = { onExpandedChange(!expanded) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TactileChip("SPEC", active = mode == VisualizerMode.SPEC,
                    onClick = { onModeChange(VisualizerMode.SPEC) })
                TactileChip("5-BND", active = mode == VisualizerMode.FIVE_BAND,
                    onClick = { onModeChange(VisualizerMode.FIVE_BAND) })
                TactileChip("OUT", active = mode == VisualizerMode.OUT,
                    onClick = { onModeChange(VisualizerMode.OUT) })
            }
            if (expanded) {
                when (mode) {
                    VisualizerMode.SPEC -> SpectrumVisualizer(viewModel::readMeteringSnapshot, compact = true)
                    VisualizerMode.FIVE_BAND -> DynamicBalancerMeter(viewModel::readMeteringSnapshot)
                    VisualizerMode.OUT -> OutputMeters(viewModel::readMeteringSnapshot, compact = false)
                }
            }
        }
    }
}

@Composable
fun LiveVisualizerHeader(viewModel: PlayerViewModel) {
    var mode by remember { mutableStateOf(VisualizerMode.SPEC) }
    var expanded by remember { mutableStateOf(true) }
    VisualizerCard(
        viewModel, mode, expanded,
        onModeChange = { mode = it },
        onExpandedChange = { expanded = it }
    )
}

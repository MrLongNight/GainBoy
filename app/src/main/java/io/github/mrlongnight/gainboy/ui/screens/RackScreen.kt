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
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.DynamicBalancerPanel
import io.github.mrlongnight.gainboy.ui.controls.LookaheadLimiterPanel
import io.github.mrlongnight.gainboy.ui.controls.SidechainAgcPanel
import io.github.mrlongnight.gainboy.ui.controls.PresetBar
import io.github.mrlongnight.gainboy.ui.controls.StaticEqPanel
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.visualizer.DynamicBalancerMeter
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters
import io.github.mrlongnight.gainboy.ui.visualizer.SpectrumVisualizer
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
private enum class RackSection{EQ,BAL,AGC,LIM}
private enum class VisualizerMode{SPEC,FIVE_BAND,OUT}
@Composable fun RackScreen(state:PlayerUiState,viewModel:PlayerViewModel,modifier:Modifier=Modifier){
 var section by remember{mutableStateOf(RackSection.EQ)}
 var visualizerMode by remember{mutableStateOf(VisualizerMode.SPEC)}
 var visualizerExpanded by remember{mutableStateOf(true)}
 Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
  PresetBar(state,viewModel)
  Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=GainBoyColors.Card),border=BorderStroke(1.dp,GainBoyColors.Outline)){
   Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Text("LIVE VISUALIZER",color=GainBoyColors.Olive);Spacer(Modifier.weight(1f));TactileChip(if(visualizerExpanded)"HIDE" else "SHOW",onClick={visualizerExpanded=!visualizerExpanded})}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
     TactileChip("SPEC",active=visualizerMode==VisualizerMode.SPEC,onClick={visualizerMode=VisualizerMode.SPEC})
     TactileChip("5-BND",active=visualizerMode==VisualizerMode.FIVE_BAND,onClick={visualizerMode=VisualizerMode.FIVE_BAND})
     TactileChip("OUT",active=visualizerMode==VisualizerMode.OUT,onClick={visualizerMode=VisualizerMode.OUT})
    }
    if(visualizerExpanded)when(visualizerMode){
     VisualizerMode.SPEC->SpectrumVisualizer(viewModel::readMeteringSnapshot,compact=true)
     VisualizerMode.FIVE_BAND->DynamicBalancerMeter(viewModel::readMeteringSnapshot)
     VisualizerMode.OUT->OutputMeters(viewModel::readMeteringSnapshot,compact=false)
    }
   }
  }
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RackSection.entries.forEach{item->TactileChip(item.name,active=section==item,onClick={section=item})}}
  when(section){
   RackSection.EQ->StaticEqPanel(state,viewModel)
   RackSection.LIM->LookaheadLimiterPanel(state,viewModel)
   RackSection.BAL->DynamicBalancerPanel(state,viewModel)
   RackSection.AGC->SidechainAgcPanel(state,viewModel)
  }
 }
}
@Composable private fun PlaceholderPanel(title:String,description:String){
 Card(colors=CardDefaults.cardColors(containerColor=GainBoyColors.Card),border=BorderStroke(1.dp,GainBoyColors.Outline)){
  Column(Modifier.padding(20.dp)){Text(title,color=GainBoyColors.Amber);Text(description,color=GainBoyColors.Muted)}
 }
}
package io.github.mrlongnight.gainboy.ui.screens
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.GainBoyTypography
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters
import java.util.Locale
@Composable fun PlayerScreen(state:PlayerUiState,viewModel:PlayerViewModel,modifier:Modifier=Modifier){
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.isNotEmpty())viewModel.loadTracks(uris)}
 var seekValue by remember{mutableFloatStateOf(state.positionMs.toFloat())};var seeking by remember{mutableStateOf(false)}
 LaunchedEffect(state.positionMs,seeking){if(!seeking)seekValue=state.positionMs.toFloat()}
 Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
  Text("DECK / LOCAL PLAYBACK",color=GainBoyColors.Olive)
  Text(state.trackTitle,style=androidx.compose.material3.MaterialTheme.typography.headlineMedium)
  Row(verticalAlignment=Alignment.CenterVertically){Text(formatTime(state.positionMs),color=GainBoyColors.Olive,style=GainBoyTypography.labelMedium);Spacer(Modifier.weight(1f));Text(formatTime(state.durationMs),color=GainBoyColors.Muted,style=GainBoyTypography.labelMedium)}
  Slider(value=seekValue.coerceIn(0f,state.durationMs.coerceAtLeast(1L).toFloat()),onValueChange={seeking=true;seekValue=it},onValueChangeFinished={seeking=false;viewModel.seekTo(seekValue.toLong())},valueRange=0f..state.durationMs.coerceAtLeast(1L).toFloat())
  TactileChip("DATEIEN / SET WÄHLEN",onClick={picker.launch(arrayOf("audio/*"))})
  OutputMeters(meteringProvider=viewModel::readMeteringSnapshot,compact=true)
  TactileChip("SET ANALYSIEREN",onClick=viewModel::analyzeCurrentTrack)
  state.analysisStatus?.let { Text(it,color=GainBoyColors.Muted) }
  state.analysisResult?.let { result ->
   Text(
    String.format(Locale.US,"LUFS %.1f · RMS %.1f dBFS · Peak %.1f dBFS · Headroom %.1f dB",result.estimatedLufs,result.rmsDbfs,result.peakDbfs,result.headroomDb),
    color=GainBoyColors.Olive,
    style=GainBoyTypography.labelMedium
   )
   TactileChip(
    String.format(Locale.US,"TRIM ANWENDEN  %+0.1f dB",result.recommendedTrimDb),
    onClick=viewModel::applyRecommendedTrim
   )
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
   TactileChip("PREV",onClick=viewModel::previous);TactileChip("−30s",onClick=viewModel::skipBack30Seconds)
   TactileChip(if(state.isPlaying)"PAUSE" else "PLAY",active=true,play=true,onClick=viewModel::playPause)
   TactileChip("+30s",onClick=viewModel::skipForward30Seconds);TactileChip("NEXT",onClick=viewModel::next)
  }
  if(state.queue.isNotEmpty()){
   Text("QUEUE",color=GainBoyColors.Muted)
   state.queue.forEachIndexed{index,track->Text((if(index==state.queueIndex)"▶  " else "    ")+track.title,color=if(index==state.queueIndex)GainBoyColors.Olive else GainBoyColors.Text)}
  }
 }
}
private fun formatTime(value:Long):String{
 val seconds=value.coerceAtLeast(0L)/1000L;val hours=seconds/3600L;val minutes=(seconds%3600L)/60L;val remainder=seconds%60L
 return if(hours>0)String.format(Locale.US,"%d:%02d:%02d",hours,minutes,remainder) else String.format(Locale.US,"%02d:%02d",minutes,remainder)
}
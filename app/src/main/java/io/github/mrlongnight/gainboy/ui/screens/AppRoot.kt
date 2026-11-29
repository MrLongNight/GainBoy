package io.github.mrlongnight.gainboy.ui.screens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerTab
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.GainBoyTypography
import java.util.Locale
@Composable fun AppRoot(viewModel:PlayerViewModel){
 val state by viewModel.uiState.collectAsState()
 Scaffold(containerColor=GainBoyColors.Background,bottomBar={
  NavigationBar(containerColor=GainBoyColors.Card){
   NavigationBarItem(selected=state.activeTab==PlayerTab.PLAYER,onClick={viewModel.setActiveTab(PlayerTab.PLAYER)},icon={Text("DECK")},label=null)
   NavigationBarItem(selected=state.activeTab==PlayerTab.RACK,onClick={viewModel.setActiveTab(PlayerTab.RACK)},icon={Text("RACK")},label=null)
  }
 }){padding->
  Column(Modifier.fillMaxSize().padding(padding).statusBarsPadding()){
   if(state.activeTab==PlayerTab.PLAYER)PlayerScreen(state,viewModel)
   else{
    RackScreen(state,viewModel,Modifier.weight(1f))
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
     Column(Modifier.weight(1f)){
      Text(state.trackTitle,style=MaterialTheme.typography.labelLarge)
      Text(String.format(Locale.US,"%02d:%02d",state.positionMs/60_000L,(state.positionMs/1000L)%60L),color=GainBoyColors.Olive,style=GainBoyTypography.labelMedium)
     }
     TactileChip(if(state.isPlaying)"PAUSE" else "PLAY",active=true,play=true,onClick=viewModel::playPause)
    }
   }
  }
 }
}
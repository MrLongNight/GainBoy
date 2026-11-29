package io.github.mrlongnight.gainboy.ui.controls
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.dsp.model.EqBand
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
@Composable fun StaticEqPanel(state:PlayerUiState,viewModel:PlayerViewModel){
 val settings=state.dspSettings;val eq=settings.staticEq
 DspModuleCard("STATIC EQ",eq.enabled,{viewModel.updateDspSettings(settings.copy(staticEq=eq.copy(enabled=it))) }){
  Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
   PrecisionSlider("Pre-Gain",settings.preGainDb,-12f..12f,"dB",0f){viewModel.updateDspSettings(settings.copy(preGainDb=it))}
   PrecisionSlider("Output Trim",settings.outputTrimDb,-18f..6f,"dB",0f){viewModel.updateDspSettings(settings.copy(outputTrimDb=it))}
   PrecisionSlider("Sub-Bass Shelf",eq.subBassShelfDb,-18f..18f,"dB",0f){viewModel.updateDspSettings(settings.copy(staticEq=eq.copy(subBassShelfDb=it)))}
   PrecisionSlider("Shelf-Frequenz",eq.subBassShelfHz,20f..150f,"Hz",55f){viewModel.updateDspSettings(settings.copy(staticEq=eq.copy(subBassShelfHz=it)))}
   eq.bands.forEachIndexed{index,band->
    Text("BAND "+(index+1))
    TactileChip(
     if(band.enabled) "BAND AKTIV" else "BAND BYPASS",
     active=band.enabled,
     onClick={updateBand(eq.bands,index,band.copy(enabled=!band.enabled),settings,viewModel)}
    )
    PrecisionSlider("Frequenz",band.frequencyHz,20f..20_000f,"Hz",defaultFrequency(index)){updateBand(eq.bands,index,band.copy(frequencyHz=it),settings,viewModel)}
    PrecisionSlider("Gain",band.gainDb,-18f..18f,"dB",0f){updateBand(eq.bands,index,band.copy(gainDb=it),settings,viewModel)}
    PrecisionSlider("Q",band.q,0.2f..10f,"Q",0.707f){updateBand(eq.bands,index,band.copy(q=it),settings,viewModel)}
   }
  }
 }
}
private fun updateBand(bands:List<EqBand>,index:Int,value:EqBand,settings:DspSettings,viewModel:PlayerViewModel){
 val updated=bands.toMutableList();updated[index]=value
 viewModel.updateDspSettings(settings.copy(staticEq=settings.staticEq.copy(bands=updated)))
}
private fun defaultFrequency(index:Int)=when(index){0->120f;1->800f;2->3500f;else->10_000f}
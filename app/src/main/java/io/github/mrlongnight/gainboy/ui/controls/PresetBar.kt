package io.github.mrlongnight.gainboy.ui.controls
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.dsp.model.DspPreset
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import java.util.UUID
@Composable fun PresetBar(state:PlayerUiState,viewModel:PlayerViewModel){
 var saveDialog by remember{mutableStateOf(false)};var deleteDialog by remember{mutableStateOf(false)};var presetName by remember{mutableStateOf("")}
 Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
  Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
   (state.factoryPresets+state.customPresets).forEach{preset->TactileChip(preset.name,active=state.dspSettings==preset.settings,onClick={viewModel.selectPreset(preset)})}
  }
  Row(verticalAlignment=Alignment.CenterVertically){
   OutlinedButton(onClick={presetName="";saveDialog=true}){Text("Preset speichern")}
   if(state.customPresets.isNotEmpty())TextButton(onClick={deleteDialog=true}){Text("Custom löschen")}
   Spacer(Modifier.weight(1f));Text("MASTER DSP")
   Switch(checked=!state.dspSettings.masterBypass,onCheckedChange={viewModel.updateDspSettings(state.dspSettings.copy(masterBypass=!it))},colors=SwitchDefaults.colors(checkedThumbColor=GainBoyColors.Play,checkedTrackColor=GainBoyColors.Play.copy(alpha=0.45f)))
  }
 }
 if(saveDialog)AlertDialog(
  onDismissRequest={saveDialog=false},title={Text("Custom-Preset speichern")},
  text={OutlinedTextField(value=presetName,onValueChange={presetName=it},label={Text("Name")},singleLine=true)},
  confirmButton={Button(enabled=presetName.isNotBlank(),onClick={viewModel.saveCustomPreset(DspPreset(UUID.randomUUID().toString(),presetName.trim(),state.dspSettings,false));saveDialog=false}){Text("Speichern")}},
  dismissButton={TextButton(onClick={saveDialog=false}){Text("Abbrechen")}}
 )
 if(deleteDialog)AlertDialog(
  onDismissRequest={deleteDialog=false},title={Text("Custom-Preset löschen")},
  text={Column{state.customPresets.forEach{preset->TextButton(onClick={viewModel.deleteCustomPreset(preset.id);deleteDialog=false}){Text(preset.name)}}}},
  confirmButton={TextButton(onClick={deleteDialog=false}){Text("Fertig")}}
 )
}
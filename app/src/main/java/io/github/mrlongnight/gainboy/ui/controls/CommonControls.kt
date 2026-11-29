package io.github.mrlongnight.gainboy.ui.controls
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import java.util.Locale
@Composable fun DspModuleCard(title:String,enabled:Boolean,onEnabledChange:(Boolean)->Unit,modifier:Modifier=Modifier,content:@Composable ()->Unit){
 Card(modifier.fillMaxWidth(),shape=RoundedCornerShape(8.dp),border=BorderStroke(1.dp,GainBoyColors.Outline),colors=CardDefaults.cardColors(containerColor=GainBoyColors.Card)){
  Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Row(verticalAlignment=Alignment.CenterVertically){Text(title,style=MaterialTheme.typography.titleMedium);Spacer(Modifier.weight(1f));Switch(checked=enabled,onCheckedChange=onEnabledChange)}
   content()
  }
 }
}
@Composable fun PrecisionSlider(label:String,value:Float,valueRange:ClosedFloatingPointRange<Float>,unit:String,defaultValue:Float,modifier:Modifier=Modifier,onValueChange:(Float)->Unit){
 Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(2.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){
   Text(label,modifier=Modifier.weight(1f))
   Text(String.format(Locale.US,"%.1f %s",value,unit),modifier=Modifier.pointerInput(defaultValue){detectTapGestures(onDoubleTap={onValueChange(defaultValue)})},color=GainBoyColors.Olive,fontFamily=FontFamily.Monospace)
  }
  Slider(value=value.coerceIn(valueRange),onValueChange=onValueChange,valueRange=valueRange)
 }
}
@Composable fun TactileChip(label:String,active:Boolean=false,play:Boolean=false,onClick:()->Unit,modifier:Modifier=Modifier){
 val color=when{play->GainBoyColors.Play;active->GainBoyColors.Olive;else->GainBoyColors.Card}
 Surface(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(8.dp),color=color,contentColor=if(play)GainBoyColors.Text else if(active)GainBoyColors.Background else GainBoyColors.Text,border=BorderStroke(1.dp,if(active||play)color else GainBoyColors.Outline)){
  Text(label,modifier=Modifier.padding(horizontal=14.dp,vertical=10.dp))
 }
}
package io.github.mrlongnight.gainboy.ui
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import io.github.mrlongnight.gainboy.service.DspEngineBridge
import io.github.mrlongnight.gainboy.service.PlaybackService
import java.util.concurrent.Executor
class MainActivity:ComponentActivity(){
 private var controller:MediaController?=null
 private var future:com.google.common.util.concurrent.ListenableFuture<MediaController>?=null
 private var pendingTrack:Uri?=null
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  val token=SessionToken(this,ComponentName(this,PlaybackService::class.java))
  future=MediaController.Builder(this,token).buildAsync().also{f->
   f.addListener({if(!isFinishing&&!isDestroyed){controller=f.get();pendingTrack?.let{loadTrack(it);pendingTrack=null}}},Executor{it.run()})
  }
  DspEngineBridge.setMeteringActive(true)
  setContent{MaterialTheme{SmokeTestScreen(::chooseTrack,::togglePlayback)}}
 }
 private fun chooseTrack(uri:Uri){if(controller==null)pendingTrack=uri else loadTrack(uri)}
 private fun loadTrack(uri:Uri){controller?.setMediaItem(MediaItem.fromUri(uri));controller?.prepare()}
 private fun togglePlayback(){controller?.let{if(it.isPlaying)it.pause() else it.play()}}
 override fun onDestroy(){
  DspEngineBridge.setMeteringActive(false)
  future?.let{MediaController.releaseFuture(it)}
  controller=null;pendingTrack=null;super.onDestroy()
 }
}
@Composable private fun SmokeTestScreen(onChoose:(Uri)->Unit,onToggle:()->Unit){
 var bypass by remember{mutableStateOf(false)};var gain by remember{mutableFloatStateOf(0f)}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)onChoose(uri)}
 Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.spacedBy(20.dp)){
  Button(onClick={picker.launch(arrayOf("audio/*"))}){Text("Audio-Datei wählen")}
  Button(onClick=onToggle){Text("Play / Pause")}
  Column{Text("Master-Bypass");Switch(checked=bypass,onCheckedChange={bypass=it;DspEngineBridge.setSettings(DspSettings(masterBypass=it,preGainDb=gain))})}
  Column{Text("Pre-Gain");Slider(value=gain,onValueChange={gain=it;DspEngineBridge.setSettings(DspSettings(masterBypass=bypass,preGainDb=it))},valueRange=-12f..12f)}
 }
}
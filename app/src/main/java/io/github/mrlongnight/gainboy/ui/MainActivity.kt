package io.github.mrlongnight.gainboy.ui
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import io.github.mrlongnight.gainboy.ui.screens.AppRoot
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyTheme
class MainActivity:ComponentActivity(){
 /** Android 13+ hides the media notification (lock screen / shade controls) without this runtime permission. */
 private val notificationPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()){}
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  WindowCompat.setDecorFitsSystemWindows(window,false)
  if(savedInstanceState==null&&Build.VERSION.SDK_INT>=Build.VERSION_CODES.TIRAMISU&&
   ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
   notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
  val viewModel=ViewModelProvider(this)[PlayerViewModel::class.java]
  lifecycle.addObserver(LifecycleEventObserver{_,event->
   when(event){Lifecycle.Event.ON_START->viewModel.setUiForeground(true);Lifecycle.Event.ON_STOP->viewModel.setUiForeground(false);else->Unit}
  })
  setContent{GainBoyTheme{AppRoot(viewModel)}}
 }
}

package io.github.mrlongnight.gainboy.ui.controls
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import java.util.Locale
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
@Composable fun LookaheadLimiterPanel(state:PlayerUiState,viewModel:PlayerViewModel){
 val settings=state.dspSettings;val limiter=settings.limiter
 DspModuleCard("LOOKAHEAD LIMITER",limiter.enabled,{viewModel.updateDspSettings(settings.copy(limiter=limiter.copy(enabled=it))) }){
  Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
   PrecisionSlider("Output Drive",limiter.driveDb,-12f..12f,"dB",0f){viewModel.updateDspSettings(settings.copy(limiter=limiter.copy(driveDb=it)))}
   PrecisionSlider("Makeup",limiter.makeupDb,-12f..12f,"dB",0f){viewModel.updateDspSettings(settings.copy(limiter=limiter.copy(makeupDb=it)))}
   PrecisionSlider("Ceiling",limiter.ceilingDbtp,-12f..0f,"dBTP",-1f){viewModel.updateDspSettings(settings.copy(limiter=limiter.copy(ceilingDbtp=it)))}
   PrecisionSlider("Lookahead",limiter.lookaheadMs,0f..10f,"ms",5f){viewModel.updateDspSettings(settings.copy(limiter=limiter.copy(lookaheadMs=it)))}
   val actualLatencyUs = viewModel.limiterLatencyUs
   val dspBypassed = settings.masterBypass || !limiter.enabled
   val latencyMs = if (dspBypassed) 0f else if (actualLatencyUs > 0L) actualLatencyUs / 1000f else limiter.lookaheadMs.coerceIn(0f, 10f)
   Text(String.format(Locale.US, "Signal-Latenz: %.3f ms", latencyMs))
   PrecisionSlider("Release",limiter.releaseMs,5f..2000f,"ms",80f){viewModel.updateDspSettings(settings.copy(limiter=limiter.copy(releaseMs=it)))}
  }
 }
}
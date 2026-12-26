package io.github.mrlongnight.gainboy.ui.screens

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.data.PipelineLog
import io.github.mrlongnight.gainboy.ui.GainBoyBootChime
import io.github.mrlongnight.gainboy.ui.state.PlayerTab
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors

@Composable
fun AppRoot(viewModel: PlayerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val appearance by viewModel.uiAppearanceController.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var bootAnimationVisible by rememberSaveable { mutableStateOf(appearance.bootAnimationEnabled) }
    val showingSettings = state.activeTab == PlayerTab.SETTINGS

    LaunchedEffect(appearance.bootAnimationEnabled) {
        if (!appearance.bootAnimationEnabled) bootAnimationVisible = false
    }

    // Records why the start sound may stay silent on a device.
    LaunchedEffect(Unit) {
        if (bootAnimationVisible) {
            runCatching {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                PipelineLog.record(
                    context.applicationContext,
                    "boot_sound enabled=" + appearance.bootSoundEnabled +
                        " ringerMode=" + audio.ringerMode +
                        " mediaVolume=" + audio.getStreamVolume(AudioManager.STREAM_MUSIC) +
                        "/" + audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) +
                        " mediaMuted=" + audio.isStreamMute(AudioManager.STREAM_MUSIC)
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = GainBoyColors.Background,
            topBar = {
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            viewModel.setActiveTab(
                                if (showingSettings) PlayerTab.PLAYER else PlayerTab.SETTINGS
                            )
                        }
                    ) {
                        Icon(
                            imageVector = if (showingSettings) {
                                Icons.Filled.ArrowBack
                            } else {
                                Icons.Filled.Settings
                            },
                            contentDescription = null,
                            tint = GainBoyColors.Olive
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (showingSettings) "ZURÜCK" else "EINSTELLUNGEN",
                            color = GainBoyColors.Olive
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (showingSettings) {
                    SettingsScreen(state, viewModel)
                } else {
                    PlayerScreen(state, viewModel)
                }
            }
        }
        if (bootAnimationVisible && appearance.bootAnimationEnabled) {
            GainBoyBootAnimation(
                bootSoundEnabled = appearance.bootSoundEnabled,
                onChime = { GainBoyBootChime.playIfAllowed(context) },
                onGameIntroSound = { GainBoyBootChime.playGameIntroIfAllowed(context) },
                onTransitionSound = { GainBoyBootChime.playPixelTransitionIfAllowed(context) },
                onFinished = { bootAnimationVisible = false }
            )
        }
    }
}

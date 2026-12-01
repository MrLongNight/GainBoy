package io.github.mrlongnight.gainboy.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasAudioPermission by remember(permission) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) viewModel.refreshAudioLibrary()
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) viewModel.refreshAudioLibrary()
    }

    Column(
        modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("GAINBOY", color = GainBoyColors.Olive)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.trackTitle == "No track selected") "WIEDERGABE" else state.trackTitle,
                    color = GainBoyColors.Text,
                    maxLines = 1
                )
                Text(
                    if (state.isPlaying) "LÄUFT" else "BEREIT",
                    color = GainBoyColors.Muted
                )
            }
            TactileChip(
                if (state.isPlaying) "PAUSE" else "PLAY",
                active = true,
                play = state.isPlaying,
                onClick = viewModel::playPause
            )
        }
        OutputMeters(
            meteringProvider = viewModel::readMeteringSnapshot,
            modifier = Modifier.fillMaxWidth(),
            compact = false
        )
        if (!hasAudioPermission) {
            TactileChip(
                "ZUGRIFF AUF MUSIK ERLAUBEN",
                active = true,
                onClick = { permissionLauncher.launch(permission) }
            )
        }
        AudioLibraryPanel(
            state = viewModel.audioLibraryState.collectAsState().value,
            onRefresh = viewModel::refreshAudioLibrary,
            onPlayTrack = viewModel::playLibraryTrack,
            onHideTrack = viewModel::hideAudioTrack,
            permissionGranted = hasAudioPermission,
            modifier = Modifier.weight(1f)
        )
    }
}

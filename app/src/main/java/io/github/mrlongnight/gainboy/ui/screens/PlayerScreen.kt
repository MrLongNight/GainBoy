package io.github.mrlongnight.gainboy.ui.screens

import android.Manifest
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
import androidx.compose.ui.text.font.FontFamily
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onAudioPermissionResult(granted)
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            TactileChip(
                "SET ANALYSIEREN",
                active = state.analysisResult == null,
                onClick = viewModel::analyzeCurrentSet
            )
            state.analysisResult?.let { result ->
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(
                        String.format(Locale.US, "%.1f LUFS · %.1f dB Peak", result.estimatedLufs, result.peakDbfs),
                        color = GainBoyColors.Text,
                        fontFamily = FontFamily.Monospace
                    )
                    TactileChip(
                        String.format(Locale.US, "TRIM %+.1f dB ANWENDEN", result.recommendedTrimDb),
                        active = true,
                        onClick = viewModel::applyAnalysisTrim
                    )
                }
            }
        }
        state.analysisStatus?.let { status ->
            Text(status, color = GainBoyColors.Muted)
        }
        if (!state.hasAudioPermission) {
            TactileChip(
                "ZUGRIFF AUF MUSIK ERLAUBEN",
                active = true,
                onClick = { permissionLauncher.launch(permission) }
            )
        }
        AudioLibraryPanel(
            state = viewModel.audioLibraryState.collectAsState().value,
            onPlayTrack = viewModel::playLibraryTrack,
            onHideTrack = viewModel::hideAudioTrack,
            permissionGranted = state.hasAudioPermission,
            modifier = Modifier.weight(1f)
        )
    }
}

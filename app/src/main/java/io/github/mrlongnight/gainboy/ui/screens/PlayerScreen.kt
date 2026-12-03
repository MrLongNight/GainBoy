package io.github.mrlongnight.gainboy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors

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
    val library by viewModel.audioLibraryState.collectAsStateWithLifecycle()
    val waveform by viewModel.waveformState.collectAsStateWithLifecycle()
    val artwork by viewModel.artworkState.collectAsStateWithLifecycle()

    AudioLibraryPanel(
        state = library,
        currentTrackUri = state.currentTrackUri,
        onPlayTrack = { track ->
            val startIndex = library.tracks.indexOfFirst { it.uri == track.uri }
            if (startIndex >= 0) viewModel.playLibraryQueue(library.tracks, startIndex)
        },
        onHideTrack = viewModel::hideAudioTrack,
        permissionGranted = state.hasAudioPermission,
        modifier = modifier.fillMaxSize(),
        headerContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerNowPlaying(
                    state = state,
                    waveform = waveform,
                    artwork = artwork,
                    viewModel = viewModel
                )
                state.analysisStatus
                    ?.takeUnless { status ->
                        status == "Analyse abgeschlossen" || status == "Analyse aus Cache"
                    }
                    ?.let { status ->
                        Text(status, color = GainBoyColors.Muted)
                    }
                state.pendingAnalysisCount?.takeIf { it > 0 }?.let { count ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "$count neue Sets noch nicht analysiert",
                            color = GainBoyColors.Muted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TactileChip(
                                "ANALYSE STARTEN",
                                active = true,
                                onClick = viewModel.batchAnalysisController::start
                            )
                            TactileChip(
                                "SPÄTER",
                                active = false,
                                onClick = viewModel::dismissPendingAnalysisBanner
                            )
                        }
                    }
                }
                if (!state.hasAudioPermission) {
                    TactileChip(
                        "MUSIKZUGRIFF ERLAUBEN",
                        active = true,
                        onClick = { permissionLauncher.launch(permission) }
                    )
                }
            }
        }
    )
}

package io.github.mrlongnight.gainboy.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import java.util.Locale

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
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.loadTracks(uris)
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
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        headerContent = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("GAINBOY", color = GainBoyColors.Olive)
                TactileChip(
                    "DATEIEN / SET WÄHLEN",
                    active = true,
                    onClick = { filePicker.launch(arrayOf("audio/*")) }
                )
                PlayerNowPlaying(
                    state = state,
                    waveform = waveform,
                    artwork = artwork,
                    viewModel = viewModel
                )
                state.analysisResult?.let { result ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            String.format(
                                Locale.US,
                                "%.1f LUFS · %.1f dB Peak",
                                result.estimatedLufs,
                                result.peakDbfs
                            ),
                            color = GainBoyColors.Text
                        )
                        TactileChip(
                            String.format(Locale.US, "TRIM %+.1f dB ANWENDEN", result.recommendedTrimDb),
                            active = true,
                            onClick = viewModel::applyAnalysisTrim
                        )
                    }
                }
                state.analysisStatus?.let { status ->
                    Text(status, color = GainBoyColors.Muted)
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

package io.github.mrlongnight.gainboy.ui.screens

import android.Manifest
import android.content.Context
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.visualizer.SpectrumVisualizer
import kotlinx.coroutines.delay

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

    // Without audio no new meter frames arrive, so drop the level bars back to zero.
    LaunchedEffect(state.isPlaying) {
        if (!state.isPlaying) {
            delay(200L)
            StereoRmsEvents.reset()
        }
    }

    val context = LocalContext.current
    val viewPreferences = remember {
        context.getSharedPreferences("player_view", Context.MODE_PRIVATE)
    }
    var showSpectrum by remember {
        mutableStateOf(viewPreferences.getBoolean("show_spectrum", true))
    }
    var showStatus by remember {
        mutableStateOf(viewPreferences.getBoolean("show_status", true))
    }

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
                if (showSpectrum) {
                    SpectrumVisualizer(
                        viewModel::readMeteringSnapshot,
                        compact = true
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TactileChip(
                        "SPEKTRUM",
                        active = showSpectrum,
                        onClick = {
                            showSpectrum = !showSpectrum
                            viewPreferences.edit().putBoolean("show_spectrum", showSpectrum).apply()
                        }
                    )
                    TactileChip(
                        "STATUS",
                        active = showStatus,
                        onClick = {
                            showStatus = !showStatus
                            viewPreferences.edit().putBoolean("show_status", showStatus).apply()
                        }
                    )
                }
                state.analysisStatus
                    ?.takeIf { showStatus }
                    ?.takeUnless { status ->
                        status == "Analyse abgeschlossen" || status == "Analyse aus Cache"
                    }
                    ?.let { status ->
                        Text(
                            status,
                            color = GainBoyColors.Muted,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                state.pendingAnalysisCount?.takeIf { it > 0 }?.let { count ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "$count neue Sets werden automatisch analysiert",
                            color = GainBoyColors.Muted
                        )
                        TactileChip(
                            "AUSBLENDEN",
                            active = false,
                            onClick = viewModel::dismissPendingAnalysisBanner
                        )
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

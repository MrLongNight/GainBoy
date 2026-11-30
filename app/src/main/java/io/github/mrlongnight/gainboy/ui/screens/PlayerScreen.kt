package io.github.mrlongnight.gainboy.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
    val context = LocalContext.current
    val library by viewModel.audioLibraryState.collectAsState()
    val waveform by viewModel.waveformState.collectAsState()
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.refreshAudioLibrary()
    }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (!uris.isNullOrEmpty()) viewModel.loadTracks(uris)
    }

    LaunchedEffect(permission) {
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            viewModel.refreshAudioLibrary()
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("GAINBOY / LOCAL DECK", color = GainBoyColors.Olive)
        TactileChip(
            "AUDIO-ZUGRIFF ERLAUBEN",
            active = true,
            onClick = {
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.refreshAudioLibrary()
                } else {
                    permissionLauncher.launch(permission)
                }
            }
        )
        AudioLibraryPanel(
            state = library,
            onRefresh = {
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.refreshAudioLibrary()
                } else {
                    permissionLauncher.launch(permission)
                }
            },
            onOpenFolder = viewModel::openAudioFolder,
            onShowAll = viewModel::showAllAudioTracks,
            onShowFolders = viewModel::showAudioFolders,
            onPlayQueue = viewModel::playLibraryQueue
        )
        TactileChip("DATEIEN IMPORTIEREN / MEHRERE WÄHLEN", onClick = { picker.launch(arrayOf("audio/*")) })
        WaveformDeck(
            state = state,
            waveform = waveform,
            viewModel = viewModel,
            meteringProvider = viewModel::readMeteringSnapshot
        )
        TactileChip("SET ANALYSIEREN", onClick = viewModel::analyzeCurrentTrack)
        state.analysisStatus?.let { Text(it, color = GainBoyColors.Muted) }
        state.analysisResult?.let { result ->
            Text(
                String.format(
                    java.util.Locale.US,
                    "LUFS %.1f · RMS %.1f dBFS · Peak %.1f dBFS · Headroom %.1f dB",
                    result.estimatedLufs,
                    result.rmsDbfs,
                    result.peakDbfs,
                    result.headroomDb
                ),
                color = GainBoyColors.Olive
            )
            if (state.analysisStatus == "Analyse abgeschlossen") {
                TactileChip(
                    String.format(java.util.Locale.US, "TRIM ANWENDEN  %+0.1f dB", result.recommendedTrimDb),
                    onClick = viewModel::applyRecommendedTrim
                )
            }
        }
        if (state.queue.isNotEmpty()) {
            Text("WIEDERGABELISTE · ${state.queue.size} TITEL", color = GainBoyColors.Olive)
            state.queue.forEachIndexed { index, track ->
                androidx.compose.foundation.layout.Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        (if (index == state.queueIndex) "▶  " else "") + track.title,
                        modifier = Modifier.weight(1f),
                        color = if (index == state.queueIndex) GainBoyColors.Olive else GainBoyColors.Text,
                        maxLines = 1
                    )
                    if (index != state.queueIndex) {
                        TactileChip("SPIELEN", onClick = { viewModel.playQueueItem(index) })
                    }
                }
            }
        }
    }
}

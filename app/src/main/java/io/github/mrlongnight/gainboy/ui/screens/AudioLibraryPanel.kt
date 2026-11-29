package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.AudioLibraryState
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import java.util.Locale

@Composable
fun AudioLibraryPanel(
    state: AudioLibraryState,
    onRefresh: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onShowAll: () -> Unit,
    onShowFolders: () -> Unit,
    onPlayQueue: (List<AudioLibraryTrack>, Int) -> Unit
) {
    val folder = state.folderPath.trimEnd('/')
    val directTracks = state.tracks.filter { it.folderPath.trimEnd('/') == folder }
    val tracks = if (state.showAllTracks) state.tracks else directTracks
    val folderQueueTracks = when {
        state.showAllTracks || folder.isBlank() -> state.tracks
        else -> state.tracks.filter {
            val path = it.folderPath.trimEnd('/')
            path == folder || path.startsWith("$folder/")
        }
    }
    val childFolders = if (state.showAllTracks) emptyList() else state.tracks.mapNotNull { track ->
        val path = track.folderPath.trimEnd('/')
        val rest = when {
            folder.isBlank() -> path
            path.startsWith("$folder/") -> path.removePrefix("$folder/")
            else -> ""
        }
        if (rest.isBlank()) null else {
            val child = rest.substringBefore('/')
            if (folder.isBlank()) "$child/" else "$folder/$child/"
        }
    }.distinct().sorted()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = GainBoyColors.Card)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AUDIOBIBLIOTHEK", color = GainBoyColors.Olive)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                TactileChip("AKTUALISIEREN", onClick = onRefresh)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TactileChip("ORDNER", active = !state.showAllTracks, onClick = onShowFolders)
                TactileChip("ALLE TITEL", active = state.showAllTracks, onClick = onShowAll)
            }
            if (!state.showAllTracks && folder.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ORDNER  /  $folder", color = GainBoyColors.Muted, modifier = Modifier.weight(1f))
                    val parent = folder.substringBeforeLast('/', "").let { if (it.isBlank()) "" else "$it/" }
                    TactileChip("ZURÜCK", onClick = { onOpenFolder(parent) })
                }
            } else if (state.showAllTracks) {
                Text("ALLE GEFUNDENEN AUDIODATEIEN", color = GainBoyColors.Muted)
            } else {
                Text("GERÄTEORDNER", color = GainBoyColors.Muted)
            }

            if (state.loading) Text("Bibliothek wird eingelesen …", color = GainBoyColors.Muted)
            state.error?.let { Text(it, color = GainBoyColors.Amber) }

            childFolders.forEach { path ->
                val label = path.trimEnd('/').substringAfterLast('/')
                val count = state.tracks.count { it.folderPath.startsWith(path) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("▸  $label", color = GainBoyColors.Text)
                        Text("$count Titel inklusive Unterordner", color = GainBoyColors.Muted)
                    }
                    TactileChip("ÖFFNEN", onClick = { onOpenFolder(path) })
                }
            }

            if (tracks.isNotEmpty() || folderQueueTracks.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${tracks.size} TITEL HIER", color = GainBoyColors.Olive)
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    TactileChip(
                        "FOLDER PLAY · ${folderQueueTracks.size}",
                        active = true,
                        play = true,
                        onClick = { onPlayQueue(folderQueueTracks, 0) }
                    )
                }
            }
            tracks.forEachIndexed { index, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = GainBoyColors.Text, maxLines = 1)
                        Text(
                            listOf(track.artist, formatTrackTime(track.durationMs)).filter { it.isNotBlank() }.joinToString(" · "),
                            color = GainBoyColors.Muted,
                            maxLines = 1
                        )
                    }
                    TactileChip("PLAY", onClick = { onPlayQueue(tracks, index) })
                }
            }
            if (!state.loading && state.tracks.isEmpty() && state.error == null) {
                Text("Noch keine Dateien eingelesen. Zugriff auf Audio erlauben und aktualisieren.", color = GainBoyColors.Muted)
            }
            if (!state.showAllTracks && tracks.isEmpty() && childFolders.isEmpty() && state.tracks.isNotEmpty()) {
                Text("In diesem Ordner liegen keine Audiodateien.", color = GainBoyColors.Muted)
            }
        }
    }
}

private fun formatTrackTime(durationMs: Long): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1000L
    return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L)
}

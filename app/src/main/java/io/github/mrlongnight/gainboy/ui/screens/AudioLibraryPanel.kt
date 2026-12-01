package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    onPlayTrack: (AudioLibraryTrack) -> Unit,
    onHideTrack: (AudioLibraryTrack) -> Unit,
    permissionGranted: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MUSIKDATEIEN", color = GainBoyColors.Olive)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Text("${state.tracks.size}", color = GainBoyColors.Muted)
            TactileChip("AKTUALISIEREN", onClick = onRefresh)
        }
        if (state.loading) Text("Musik wird gesucht …", color = GainBoyColors.Muted)
        state.error?.let { Text(it, color = GainBoyColors.Amber) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(state.tracks, key = { it.uri.toString() }) { track ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = GainBoyColors.Card)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).clickable { onPlayTrack(track) }.padding(vertical = 4.dp)
                        ) {
                            Text(track.title, color = GainBoyColors.Text, maxLines = 1)
                            Text(
                                listOf(track.artist, formatTrackTime(track.durationMs))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                color = GainBoyColors.Muted,
                                maxLines = 1
                            )
                        }
                        TactileChip("AUSBLENDEN", onClick = { onHideTrack(track) })
                    }
                }
            }
            if (!state.loading && state.tracks.isEmpty() && state.error == null) {
                item {
                    Text(if (permissionGranted) "Keine Audiodateien gefunden." else "Audiozugriff erlauben, um Musik anzuzeigen.", color = GainBoyColors.Muted)
                }
            }
        }
    }
}

private fun formatTrackTime(durationMs: Long): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1000L
    return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L)
}

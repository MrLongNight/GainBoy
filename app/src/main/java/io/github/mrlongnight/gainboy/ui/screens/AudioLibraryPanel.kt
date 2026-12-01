package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import io.github.mrlongnight.gainboy.ui.state.AudioLibraryState
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import java.util.Locale

@Composable
fun AudioLibraryPanel(
    state: AudioLibraryState,
    currentTrackUri: String?,
    onPlayTrack: (AudioLibraryTrack) -> Unit,
    onHideTrack: (AudioLibraryTrack) -> Unit,
    permissionGranted: Boolean = true,
    modifier: Modifier = Modifier,
    headerContent: @Composable () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "player-header") { headerContent() }
        item(key = "library-heading") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("BIBLIOTHEK", color = GainBoyColors.Olive)
                Spacer(Modifier.weight(1f))
                Text(state.tracks.size.toString(), color = GainBoyColors.Muted)
            }
        }
        if (state.loading) {
            item { Text("Musik wird gesucht …", color = GainBoyColors.Muted) }
        }
        state.error?.let { error ->
            item { Text(error, color = GainBoyColors.Amber) }
        }
        items(state.tracks, key = { it.uri.toString() }) { track ->
            val isCurrentTrack = track.uri.toString() == currentTrackUri
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isCurrentTrack) GainBoyColors.Outline else GainBoyColors.Card
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                            .clickable { onPlayTrack(track) }
                            .padding(vertical = 7.dp)
                    ) {
                        Text(track.title, color = GainBoyColors.Text, maxLines = 1)
                        Text(
                            listOf(track.artist, formatTrackTime(track.durationMs))
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            color = GainBoyColors.Muted,
                            maxLines = 1
                        )
                    }
                    IconButton(
                        onClick = { onHideTrack(track) },
                        modifier = Modifier.semantics { contentDescription = "Dauerhaft ausblenden" }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            tint = GainBoyColors.Muted
                        )
                    }
                }
            }
        }
        if (!state.loading && state.tracks.isEmpty() && state.error == null) {
            item {
                Text(
                    if (permissionGranted) "Keine Audiodateien gefunden." else "Audiozugriff erlauben, um Musik anzuzeigen.",
                    color = GainBoyColors.Muted
                )
            }
        }
    }
}

private fun formatTrackTime(durationMs: Long): String {
    val seconds = durationMs.coerceAtLeast(0L) / 1000L
    return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L)
}

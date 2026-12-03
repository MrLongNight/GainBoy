package io.github.mrlongnight.gainboy.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.mrlongnight.gainboy.data.AudioArtworkRepository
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
    val artworkRepository = remember { AudioArtworkRepository() }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "player-header") { headerContent() }
        if (state.loading) {
            item { Text("Musik wird gesucht …", color = GainBoyColors.Muted) }
        }
        state.error?.let { error ->
            item { Text(error, color = GainBoyColors.Amber) }
        }
        items(state.tracks, key = { it.uri.toString() }) { track ->
            val isCurrentTrack = track.uri.toString() == currentTrackUri
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isCurrentTrack) GainBoyColors.Outline else GainBoyColors.Card
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LibraryTrackArtwork(track, artworkRepository)
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 10.dp)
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


@Composable
private fun LibraryTrackArtwork(
    track: AudioLibraryTrack,
    repository: AudioArtworkRepository
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, track.uri, repository) {
        value = repository.load(context, track.uri)
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "${track.album} Cover",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
        )
    } else {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(8.dp),
            color = GainBoyColors.Background
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("♫", color = GainBoyColors.Olive, fontSize = 28.sp)
            }
        }
    }
}

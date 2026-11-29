package io.github.mrlongnight.gainboy.ui.state

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack

internal fun AudioLibraryTrack.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .build()
    return MediaItem.Builder().setMediaId(id.toString()).setUri(uri)
        .setMediaMetadata(metadata).build()
}

internal fun Uri.toGainBoyMediaItem(): MediaItem {
    val rawTitle = lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
    val title = rawTitle?.takeIf { it.isNotBlank() } ?: "Audio-Datei"
    return MediaItem.Builder().setUri(this)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
}

package io.github.mrlongnight.gainboy.ui.state

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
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

internal fun Uri.toGainBoyMediaItem(resolver: ContentResolver): MediaItem {
    val displayName = runCatching {
        resolver.query(this, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    val name = displayName?.takeIf { it.isNotBlank() }
        ?: lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "Audio-Datei"
    val title = name.substringBeforeLast('.', name).ifBlank { name }
    return MediaItem.Builder().setUri(this)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
}

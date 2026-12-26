package io.github.mrlongnight.gainboy.data

import android.content.ContentUris
import android.content.ContentResolver
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AudioLibraryTrack(
    val id: Long,
    val uri: android.net.Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    /** Relative to shared storage on Android 10+, normalized with a trailing slash. */
    val folderPath: String
)

/** Shorter files are not DJ sets and stay out of the app. */
private const val MIN_LIBRARY_DURATION_MS = 210_000L

class AudioLibraryRepository(private val resolver: ContentResolver) {
    suspend fun loadTracks(): List<AudioLibraryTrack> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val base = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            base + MediaStore.Audio.Media.RELATIVE_PATH
        } else {
            base + MediaStore.Audio.Media.DATA
        }
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val result = ArrayList<AudioLibraryTrack>()
        resolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val pathCol = cursor.getColumnIndexOrThrow(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.RELATIVE_PATH
                } else {
                    MediaStore.Audio.Media.DATA
                }
            )
            while (cursor.moveToNext()) {
                // 0 means the duration is not indexed yet, for example right after copying a set.
                val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                if (durationMs in 1L until MIN_LIBRARY_DURATION_MS) continue
                val id = cursor.getLong(idCol)
                val rawPath = cursor.getString(pathCol).orEmpty()
                val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    rawPath.trim('/') + "/"
                } else {
                    val parent = File(rawPath).parentFile?.absolutePath.orEmpty()
                    val root = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
                    val relative = if (parent.startsWith("$root/")) parent.removePrefix("$root/") else parent
                    relative.trim('/') + "/"
                }
                result += AudioLibraryTrack(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    title = cursor.getString(titleCol).orEmpty().ifBlank { "Unbekannter Titel" },
                    artist = cursor.getString(artistCol).orEmpty().takeUnless { it == "<unknown>" }.orEmpty(),
                    album = cursor.getString(albumCol).orEmpty().takeUnless { it == "<unknown>" }.orEmpty(),
                    durationMs = durationMs,
                    folderPath = folder
                )
            }
        }
        result
    }
}

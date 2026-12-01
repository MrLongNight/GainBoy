package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads a stable source-version tuple from a MediaStore item URI. */
internal object MediaStoreAudioFingerprintReader {
    suspend fun read(context: Context, uri: Uri): AudioSourceFingerprint? =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        MediaStore.Audio.Media.DATE_MODIFIED,
                        MediaStore.Audio.Media.SIZE,
                        MediaStore.Audio.Media.DURATION
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) return@withContext null
                    AudioSourceFingerprint(
                        dateModifiedSeconds = cursor.longOrZero(MediaStore.Audio.Media.DATE_MODIFIED),
                        sizeBytes = cursor.longOrZero(MediaStore.Audio.Media.SIZE),
                        durationMillis = cursor.longOrZero(MediaStore.Audio.Media.DURATION)
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

    private fun android.database.Cursor.longOrZero(columnName: String): Long {
        val index = getColumnIndex(columnName)
        return if (index >= 0 && !isNull(index)) getLong(index).coerceAtLeast(0L) else 0L
    }
}

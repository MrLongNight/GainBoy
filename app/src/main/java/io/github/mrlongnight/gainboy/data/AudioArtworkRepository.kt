package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads embedded local album art without doing metadata or bitmap work on the main thread. */
class AudioArtworkRepository {
    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KILOBYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun load(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = uri.toString()
        cache.get(cacheKey)?.let { return@withContext it }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val artwork = retriever.embeddedPicture ?: return@withContext null
            if (artwork.isEmpty() || artwork.size > MAX_ARTWORK_BYTES) return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(artwork, 0, artwork.size, bounds)
            val largestDimension = maxOf(bounds.outWidth, bounds.outHeight)
            val sampleSize = when {
                largestDimension > 2048 -> 4
                largestDimension > 1024 -> 2
                else -> 1
            }
            val bitmap = BitmapFactory.decodeByteArray(
                artwork,
                0,
                artwork.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
            if (bitmap != null) cache.put(cacheKey, bitmap)
            bitmap
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private companion object {
        const val MAX_ARTWORK_BYTES = 16 * 1024 * 1024
        const val MAX_CACHE_KILOBYTES = 12 * 1024
    }
}

package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owns queue import, one-shot startup restore, and durable selected-track position. */
internal class PlayerQueueController(
    context: Context,
    private val repository: DspPreferencesRepository,
    private val scope: CoroutineScope,
    private val onQueueReady: (List<MediaItem>, Int, Boolean) -> Unit
) {
    private val resolver = context.applicationContext.contentResolver
    private val restorePolicy = SavedQueueRestorePolicy()
    private var userSelectedQueue = false
    private var importJob: Job? = null

    fun restoreSavedQueue() {
        scope.launch {
            val savedQueue = combine(repository.lastTrackUris, repository.lastQueueIndex) { uris, index ->
                uris to index
            }.first()
            val savedUris = savedQueue.first
            if (!restorePolicy.shouldRestore(savedUris, userSelectedQueue)) return@launch

            val restoredItems = withContext(Dispatchers.IO) {
                savedUris.mapNotNull { rawUri ->
                    runCatching {
                        val uri = rawUri.toUri()
                        if (uri.scheme.isNullOrBlank()) null else uri to uri.toGainBoyMediaItem(resolver)
                    }.getOrNull()
                }
            }
            if (userSelectedQueue || restoredItems.isEmpty()) return@launch

            val selectedUri = savedUris.getOrNull(savedQueue.second)
            val selectedIndex = restoredItems.indexOfFirst { it.first.toString() == selectedUri }
                .takeIf { it >= 0 } ?: 0
            onQueueReady(restoredItems.map { it.second }, selectedIndex, false)
        }
    }

    fun loadTracks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        userSelectedQueue = true
        importJob?.cancel()
        importJob = scope.launch {
            val imported = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        uri to uri.toGainBoyMediaItem(resolver)
                    }.getOrNull()
                }
            }
            if (imported.isNotEmpty()) {
                onQueueReady(imported.map { it.second }, 0, false)
                repository.saveLastTrackUris(imported.map { it.first.toString() }, currentIndex = 0)
            }
        }
    }

    fun playLibraryQueue(tracks: List<AudioLibraryTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        userSelectedQueue = true
        importJob?.cancel()
        importJob = null
        val items = tracks.map { it.toMediaItem() }
        val selectedIndex = startIndex.coerceIn(0, items.lastIndex)
        onQueueReady(items, selectedIndex, true)
        scope.launch {
            repository.saveLastTrackUris(tracks.map { it.uri.toString() }, selectedIndex)
        }
    }

    fun persistCurrentIndex(index: Int) {
        if (index < 0) return
        scope.launch { repository.saveLastQueueIndex(index) }
    }

    fun clear() {
        importJob?.cancel()
        importJob = null
    }
}

package io.github.mrlongnight.gainboy.ui.state

import android.database.ContentObserver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import io.github.mrlongnight.gainboy.data.AudioLibraryRepository
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AudioLibraryState(
    val tracks: List<AudioLibraryTrack> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val folderPath: String = "",
    val showAllTracks: Boolean = false
)

class AudioLibraryController(context: Context, private val scope: CoroutineScope) {
    private val appContext = context.applicationContext
    private val repository = AudioLibraryRepository(appContext.contentResolver)
    private val _state = MutableStateFlow(AudioLibraryState())
    val state: StateFlow<AudioLibraryState> = _state.asStateFlow()
    private val observerHandler = Handler(Looper.getMainLooper())
    private var loadJob: Job? = null
    private var observerRefreshJob: Job? = null
    private var audioObserverRegistered = false
    private var filesObserverRegistered = false
    private var allTracks: List<AudioLibraryTrack> = emptyList()
    private var hasLoaded = false
    private var hiddenTrackUris: Set<String> = emptySet()

    private val mediaStoreObserver = object : ContentObserver(observerHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleObservedRefresh()
        }

        override fun onChange(selfChange: Boolean) {
            scheduleObservedRefresh()
        }
    }

    fun setHiddenTrackUris(uris: Set<String>) {
        hiddenTrackUris = uris
        publishVisibleTracks()
    }

    fun refresh() {
        registerObserverIfNeeded()
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                allTracks = repository.loadTracks()
                hasLoaded = true
                publishVisibleTracks(loading = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SecurityException) {
                _state.value = _state.value.copy(loading = false, error = "Zugriff auf Audiodateien nicht erlaubt")
            } catch (error: Exception) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = "Audiobibliothek konnte nicht geladen werden: ${error.message ?: "Unbekannter Fehler"}"
                )
            }
        }
    }

    private fun registerObserverIfNeeded() {
        val audioCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val filesCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        if (!audioObserverRegistered) {
            audioObserverRegistered = registerCollectionObserver(audioCollection)
        }
        if (!filesObserverRegistered) {
            filesObserverRegistered = registerCollectionObserver(filesCollection)
        }
    }

    private fun registerCollectionObserver(collection: Uri): Boolean = try {
        appContext.contentResolver.registerContentObserver(collection, true, mediaStoreObserver)
        true
    } catch (_: SecurityException) {
        // The permission result can race registration; the next foreground refresh retries.
        false
    } catch (_: IllegalStateException) {
        // A provider teardown must not prevent the current one-shot library load.
        false
    }

    private fun scheduleObservedRefresh() {
        observerRefreshJob?.cancel()
        observerRefreshJob = scope.launch {
            delay(OBSERVER_DEBOUNCE_MILLIS)
            refresh()
        }
    }

    private fun unregisterObserver() {
        if (!audioObserverRegistered && !filesObserverRegistered) return
        runCatching { appContext.contentResolver.unregisterContentObserver(mediaStoreObserver) }
        audioObserverRegistered = false
        filesObserverRegistered = false
    }

    private fun publishVisibleTracks(loading: Boolean = _state.value.loading) {
        val visible = allTracks.filterNot { it.uri.toString() in hiddenTrackUris }
        _state.value = _state.value.copy(
            tracks = visible,
            loading = loading,
            loaded = hasLoaded,
            error = when {
                visible.isNotEmpty() -> null
                allTracks.isNotEmpty() -> "Alle Audiodateien sind ausgeblendet"
                hasLoaded && !loading -> "Keine Audiodateien gefunden"
                else -> null
            }
        )
    }

    fun openFolder(path: String) {
        _state.value = _state.value.copy(folderPath = path, showAllTracks = false)
    }

    fun showAllTracks() {
        _state.value = _state.value.copy(folderPath = "", showAllTracks = true)
    }

    fun showFolders() {
        _state.value = _state.value.copy(showAllTracks = false)
    }

    fun stop() {
        observerRefreshJob?.cancel()
        observerRefreshJob = null
        loadJob?.cancel()
        loadJob = null
        unregisterObserver()
    }

    private companion object {
        const val OBSERVER_DEBOUNCE_MILLIS = 350L
    }
}

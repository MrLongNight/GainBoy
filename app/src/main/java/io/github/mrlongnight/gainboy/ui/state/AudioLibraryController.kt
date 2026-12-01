package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import io.github.mrlongnight.gainboy.data.AudioLibraryRepository
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AudioLibraryState(
    val tracks: List<AudioLibraryTrack> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val folderPath: String = "",
    val showAllTracks: Boolean = false
)

class AudioLibraryController(context: Context, private val scope: CoroutineScope) {
    private val repository = AudioLibraryRepository(context.contentResolver)
    private val _state = MutableStateFlow(AudioLibraryState())
    val state: StateFlow<AudioLibraryState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var allTracks: List<AudioLibraryTrack> = emptyList()
    private var hasLoaded = false
    private var hiddenTrackUris: Set<String> = emptySet()

    fun setHiddenTrackUris(uris: Set<String>) {
        hiddenTrackUris = uris
        publishVisibleTracks()
    }

    fun refresh() {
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

    private fun publishVisibleTracks(loading: Boolean = _state.value.loading) {
        val visible = allTracks.filterNot { it.uri.toString() in hiddenTrackUris }
        _state.value = _state.value.copy(
            tracks = visible,
            loading = loading,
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
        loadJob?.cancel()
        loadJob = null
    }
}

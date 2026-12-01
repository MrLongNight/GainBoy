package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import io.github.mrlongnight.gainboy.data.AudioWaveformRepository
import io.github.mrlongnight.gainboy.data.AudioArtworkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WaveformState(
    val bars: List<Float> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

data class ArtworkState(
    val bitmap: Bitmap? = null,
    val loading: Boolean = false
)

class WaveformController(context: Context, private val scope: CoroutineScope) {
    private val repository = AudioWaveformRepository()
    private val artworkRepository = AudioArtworkRepository()
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(WaveformState())
    val state: StateFlow<WaveformState> = _state.asStateFlow()
    private val _artworkState = MutableStateFlow(ArtworkState())
    val artworkState: StateFlow<ArtworkState> = _artworkState.asStateFlow()
    private var job: Job? = null
    private var artworkJob: Job? = null
    private var currentUri: Uri? = null

    fun load(uri: Uri?) {
        if (uri == currentUri) return
        currentUri = uri
        job?.cancel()
        artworkJob?.cancel()
        if (uri == null) {
            _state.value = WaveformState()
            _artworkState.value = ArtworkState()
            return
        }
        _state.value = WaveformState(loading = true)
        _artworkState.value = ArtworkState(loading = true)
        artworkJob = scope.launch {
            try {
                _artworkState.value = ArtworkState(bitmap = artworkRepository.load(appContext, uri))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _artworkState.value = ArtworkState()
            }
        }
        job = scope.launch {
            try {
                val bars = repository.load(appContext, uri)
                _state.value = WaveformState(bars = bars)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.value = WaveformState(error = error.message ?: "Waveform nicht verfügbar")
            }
        }
    }

    fun clear() {
        job?.cancel()
        artworkJob?.cancel()
        job = null
        artworkJob = null
        currentUri = null
        _state.value = WaveformState()
        _artworkState.value = ArtworkState()
    }
}

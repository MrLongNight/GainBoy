package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import io.github.mrlongnight.gainboy.data.AudioWaveformRepository
import io.github.mrlongnight.gainboy.data.AudioWaveformWindowPlanner
import io.github.mrlongnight.gainboy.data.AudioArtworkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The bars cover windowStartMs..windowEndMs, which is wider than what is visible on screen. */
data class WaveformState(
    val bars: List<Float> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val windowStartMs: Long = 0L,
    val windowEndMs: Long = 0L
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
    private var activeWindowStartMs: Long? = null
    private var activeWindowDurationMs: Long? = null

    fun load(uri: Uri?, durationMs: Long, positionMs: Long, requestedWindowDurationMs: Long) {
        if (uri == null) {
            if (currentUri != null) {
                currentUri = null
                activeWindowStartMs = null
                activeWindowDurationMs = null
                job?.cancel()
                artworkJob?.cancel()
                _state.value = WaveformState()
                _artworkState.value = ArtworkState()
            }
            return
        }

        val trackChanged = uri != currentUri
        if (trackChanged) {
            currentUri = uri
            activeWindowStartMs = null
            activeWindowDurationMs = null
            job?.cancel()
            artworkJob?.cancel()
            _state.value = WaveformState()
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
        }

        if (durationMs <= 0L) return
        val visibleDurationMs = AudioWaveformWindowPlanner.playbackWindow(
            durationMs = durationMs,
            positionMs = positionMs,
            requestedWindowDurationMs = requestedWindowDurationMs
        ).durationMs
        // Decode twice the visible range, so the waveform can scroll while the next block loads.
        val windowDurationMs = minOf(visibleDurationMs * 2L, durationMs)
        val stepMs = (visibleDurationMs / 2L).coerceAtLeast(1L)
        val windowStartMs = (positionMs.coerceIn(0L, durationMs) / stepMs * stepMs - stepMs)
            .coerceIn(0L, durationMs - windowDurationMs)
        val windowEndMs = windowStartMs + windowDurationMs
        if (windowStartMs == activeWindowStartMs && windowDurationMs == activeWindowDurationMs) return

        activeWindowStartMs = windowStartMs
        activeWindowDurationMs = windowDurationMs
        job?.cancel()
        // Keep showing the previous block until the new one is decoded.
        _state.value = _state.value.copy(loading = true, error = null)
        job = scope.launch {
            try {
                val bars = repository.load(
                    context = appContext,
                    uri = uri,
                    requestedBars = DETAIL_BAR_COUNT,
                    windowStartUs = windowStartMs * 1_000L,
                    windowEndUs = windowEndMs * 1_000L
                )
                if (currentUri == uri && activeWindowStartMs == windowStartMs) {
                    _state.value = WaveformState(
                        bars = bars,
                        windowStartMs = windowStartMs,
                        windowEndMs = windowEndMs
                    )
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (currentUri == uri && activeWindowStartMs == windowStartMs) {
                    _state.value = WaveformState(
                        error = error.message ?: "Waveform nicht verfügbar",
                        windowStartMs = windowStartMs,
                        windowEndMs = windowEndMs
                    )
                }
            }
        }
    }

    fun clear() {
        job?.cancel()
        artworkJob?.cancel()
        job = null
        artworkJob = null
        currentUri = null
        activeWindowStartMs = null
        activeWindowDurationMs = null
        _state.value = WaveformState()
        _artworkState.value = ArtworkState()
    }

    private companion object {
        const val DETAIL_BAR_COUNT = 180
    }
}

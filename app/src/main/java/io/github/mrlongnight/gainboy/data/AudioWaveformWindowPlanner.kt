package io.github.mrlongnight.gainboy.data

data class AudioWaveformWindow(val startUs: Long, val endUs: Long)

data class AudioWaveformPlaybackWindow(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

/** Pure timeline planning for moving playback excerpts and seek-aligned waveform peak windows. */
object AudioWaveformWindowPlanner {
    const val MIN_WINDOW_US = 50_000L
    const val MAX_WINDOW_US = 250_000L
    const val MIN_PLAYBACK_WINDOW_MS = 10_000L
    const val MAX_PLAYBACK_WINDOW_MS = 120_000L

    /**
     * Selects a bounded, overlapping excerpt around the current playback position.
     * The start advances by half a window, keeping the playhead visible as playback moves.
     */
    fun playbackWindow(
        durationMs: Long,
        positionMs: Long,
        requestedWindowDurationMs: Long
    ): AudioWaveformPlaybackWindow {
        require(durationMs > 0L) { "Audio duration must be positive" }
        val windowDurationMs = minOf(
            requestedWindowDurationMs.coerceIn(MIN_PLAYBACK_WINDOW_MS, MAX_PLAYBACK_WINDOW_MS),
            durationMs
        )
        val stepMs = (windowDurationMs / 2L).coerceAtLeast(1L)
        val position = positionMs.coerceIn(0L, durationMs)
        val stepCount = position / stepMs
        val proposedStart = (stepCount * stepMs - stepMs).coerceAtLeast(0L)
        val startMs = proposedStart.coerceAtMost(durationMs - windowDurationMs)
        return AudioWaveformPlaybackWindow(startMs, startMs + windowDurationMs)
    }

    /** Progress is relative to the displayed excerpt, never to the complete set duration. */
    fun progressForPosition(windowStartMs: Long, windowEndMs: Long, positionMs: Long): Float {
        val windowDuration = windowEndMs - windowStartMs
        if (windowDuration <= 0L) return 0f
        return ((positionMs - windowStartMs).toFloat() / windowDuration.toFloat()).coerceIn(0f, 1f)
    }

    /** Converts a horizontal pointer position into an absolute position inside the excerpt. */
    fun positionAtFraction(windowStartMs: Long, windowEndMs: Long, fraction: Float): Long {
        val windowDuration = windowEndMs - windowStartMs
        if (windowDuration <= 0L) return windowStartMs
        val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        return windowStartMs + (windowDuration.toDouble() * safeFraction).toLong()
    }

    fun create(
        durationUs: Long,
        requestedBars: Int = 144,
        windowStartUs: Long = 0L,
        windowEndUs: Long = durationUs
    ): List<AudioWaveformWindow> {
        require(durationUs > 0L) { "Audio duration must be positive" }
        require(windowStartUs >= 0L && windowEndUs > windowStartUs && windowEndUs <= durationUs) {
            "Waveform window must be inside the audio duration"
        }
        val maximumBars = requestedBars.coerceIn(48, 180)
        val windowDurationUs = windowEndUs - windowStartUs
        val barCount = minOf(maximumBars, (windowDurationUs / MIN_WINDOW_US).toInt().coerceAtLeast(1))
        val sampleWindowUs = minOf(MAX_WINDOW_US, (windowDurationUs / barCount).coerceAtLeast(MIN_WINDOW_US))
        return List(barCount) { index ->
            val centerUs = windowStartUs + ((index + 0.5) * windowDurationUs / barCount).toLong()
            val startUs = (centerUs - sampleWindowUs / 2L).coerceAtLeast(windowStartUs)
            AudioWaveformWindow(startUs, (startUs + sampleWindowUs).coerceAtMost(windowEndUs))
        }
    }
}

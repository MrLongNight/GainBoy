package io.github.mrlongnight.gainboy.data

data class AudioWaveformWindow(val startUs: Long, val endUs: Long)

/** Pure timeline planner for detailed, seek-aligned waveform windows. */
object AudioWaveformWindowPlanner {
    const val MIN_WINDOW_US = 50_000L
    const val MAX_WINDOW_US = 250_000L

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

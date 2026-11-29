package io.github.mrlongnight.gainboy.data

data class AudioWaveformWindow(val startUs: Long, val endUs: Long)

/** Pure timeline planner so representative sampling can be verified without Android media APIs. */
object AudioWaveformWindowPlanner {
    const val MIN_WINDOW_US = 50_000L
    const val MAX_WINDOW_US = 250_000L

    fun create(durationUs: Long, requestedBars: Int = 144): List<AudioWaveformWindow> {
        require(durationUs > 0L) { "Audio duration must be positive" }
        val maximumBars = requestedBars.coerceIn(48, 180)
        val barCount = minOf(maximumBars, (durationUs / MIN_WINDOW_US).toInt().coerceAtLeast(1))
        val windowUs = minOf(MAX_WINDOW_US, (durationUs / barCount).coerceAtLeast(MIN_WINDOW_US))
        return List(barCount) { index ->
            val centerUs = ((index + 0.5) * durationUs / barCount).toLong()
            val startUs = (centerUs - windowUs / 2L).coerceAtLeast(0L)
            AudioWaveformWindow(startUs, (startUs + windowUs).coerceAtMost(durationUs))
        }
    }
}

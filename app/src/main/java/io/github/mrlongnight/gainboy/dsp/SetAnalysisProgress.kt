package io.github.mrlongnight.gainboy.dsp

internal class SetAnalysisProgress(
    private val durationUs: Long,
    private val onProgress: (Int, Int) -> Unit
) {
    private var lastReportedTimeUs = -1L

    fun update(sampleTimeUs: Long) {
        if (sampleTimeUs < 0L) return
        if (lastReportedTimeUs < 0L || sampleTimeUs - lastReportedTimeUs >= PROGRESS_INTERVAL_US) {
            lastReportedTimeUs = sampleTimeUs
            publish(sampleTimeUs)
        }
    }

    fun complete() {
        publish(durationUs)
    }

    private fun publish(sampleTimeUs: Long) {
        val fraction = sampleTimeUs.coerceIn(0L, durationUs).toDouble() / durationUs
        onProgress((fraction * 100.0).toInt().coerceIn(0, 100), 100)
    }

    private companion object {
        const val PROGRESS_INTERVAL_US = 1_000_000L
    }
}

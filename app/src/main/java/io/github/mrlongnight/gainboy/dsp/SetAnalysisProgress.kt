package io.github.mrlongnight.gainboy.dsp

/** Immutable progress values safe to inspect from the independent diagnostic heartbeat. */
data class SetAnalysisProgressSnapshot(
    val percent: Int,
    val mediaPositionMs: Long,
    val durationMs: Long,
    val elapsedMs: Long,
    val lastProgressAgeMs: Long
)

internal class SetAnalysisProgress(
    durationUs: Long,
    private val nowMs: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
    private val onProgress: (Int, Int) -> Unit = { _, _ -> }
) {
    private val startedAtMs = nowMs()

    @Volatile
    private var durationUs = durationUs.coerceAtLeast(0L)

    @Volatile
    private var latestMediaPositionUs = 0L

    @Volatile
    private var lastMediaAdvanceAtMs = startedAtMs

    @Volatile
    private var hasMediaPosition = false

    @Volatile
    private var latestPercent = 0

    private var lastReportedTimeUs = -1L

    fun setDurationUs(value: Long) {
        durationUs = value.coerceAtLeast(0L)
    }

    fun update(sampleTimeUs: Long) {
        if (sampleTimeUs < 0L) return
        val now = nowMs()
        val previous = latestMediaPositionUs
        if (!hasMediaPosition || sampleTimeUs > previous) {
            latestMediaPositionUs = sampleTimeUs
            lastMediaAdvanceAtMs = now
            hasMediaPosition = true
        }
        latestPercent = percentFor(latestMediaPositionUs)
        if (lastReportedTimeUs < 0L || sampleTimeUs - lastReportedTimeUs >= PROGRESS_INTERVAL_US) {
            lastReportedTimeUs = sampleTimeUs
            onProgress(latestPercent, 100)
        }
    }

    fun complete() {
        latestMediaPositionUs = durationUs
        latestPercent = 100
        lastMediaAdvanceAtMs = nowMs()
        hasMediaPosition = true
        onProgress(100, 100)
    }

    fun snapshot(): SetAnalysisProgressSnapshot {
        val now = nowMs()
        val duration = durationUs
        val mediaPosition = latestMediaPositionUs.coerceIn(0L, duration)
        return SetAnalysisProgressSnapshot(
            percent = if (duration > 0L) percentFor(mediaPosition) else latestPercent,
            mediaPositionMs = mediaPosition / 1_000L,
            durationMs = duration / 1_000L,
            elapsedMs = (now - startedAtMs).coerceAtLeast(0L),
            lastProgressAgeMs = (now - lastMediaAdvanceAtMs).coerceAtLeast(0L)
        )
    }

    private fun percentFor(sampleTimeUs: Long): Int {
        val duration = durationUs
        if (duration <= 0L) return 0
        val fraction = sampleTimeUs.coerceIn(0L, duration).toDouble() / duration
        return (fraction * 100.0).toInt().coerceIn(0, 100)
    }

    private companion object {
        const val PROGRESS_INTERVAL_US = 1_000_000L
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

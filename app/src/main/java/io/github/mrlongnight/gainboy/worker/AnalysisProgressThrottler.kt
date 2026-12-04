package io.github.mrlongnight.gainboy.worker

/** Prevents WorkManager progress writes for unchanged percentages or faster than twice per second. */
internal class AnalysisProgressThrottler(
    private val elapsedRealtimeMs: () -> Long = { System.nanoTime() / NANOS_PER_MILLI }
) {
    private var lastPublishedPercent = -1
    private var lastPublishedAtMs: Long? = null

    fun shouldPublish(percent: Int): Boolean {
        val normalized = percent.coerceIn(0, 100)
        if (normalized == lastPublishedPercent) return false

        val now = elapsedRealtimeMs()
        val previousAt = lastPublishedAtMs
        if (previousAt != null && now - previousAt < MIN_INTERVAL_MS) return false

        lastPublishedPercent = normalized
        lastPublishedAtMs = now
        return true
    }

    private companion object {
        const val MIN_INTERVAL_MS = 500L
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

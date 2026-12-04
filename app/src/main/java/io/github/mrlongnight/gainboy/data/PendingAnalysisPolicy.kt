package io.github.mrlongnight.gainboy.data

/** Android-free track input so the selection rule can be verified by ordinary JVM tests. */
internal data class PendingAnalysisTrack(
    val uri: String,
    val title: String,
    val durationMs: Long,
    val hidden: Boolean,
    val sourceFingerprint: String?
)

internal data class PendingAnalysisCacheEntry(
    val uri: String,
    val sourceFingerprint: String,
    val analyzable: Boolean
)

/** Selects visible long-form sets needing analysis, optionally ignoring existing cache entries. */
internal object PendingAnalysisPolicy {
    // Short tracks are songs rather than long-form DJ sets; exclude them from batch analysis.
    const val MIN_SET_DURATION_MS = 10 * 60 * 1_000L

    fun pendingTracks(
        tracks: List<PendingAnalysisTrack>,
        cacheEntries: List<PendingAnalysisCacheEntry>,
        forceReanalysis: Boolean = false
    ): List<PendingAnalysisTrack> {
        val cachedByUri = cacheEntries.associateBy { it.uri }
        return tracks.filter { track ->
            val fingerprint = track.sourceFingerprint
            !track.hidden &&
                track.durationMs >= MIN_SET_DURATION_MS &&
                !fingerprint.isNullOrBlank() &&
                (forceReanalysis || cachedByUri[track.uri]?.sourceFingerprint != fingerprint)
        }
    }
}

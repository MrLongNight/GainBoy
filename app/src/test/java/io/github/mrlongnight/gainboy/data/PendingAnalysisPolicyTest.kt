package io.github.mrlongnight.gainboy.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PendingAnalysisPolicyTest {

    @Test
    fun onlyVisibleLongTracksWithoutMatchingFingerprintEntriesRemainPending() {
        val tracks = listOf(
            track("missing", "fp-missing"),
            track("matching", "fp-matching"),
            track("stale", "fp-current"),
            track("failure-marker", "fp-failure"),
            track("hidden", "fp-hidden", hidden = true),
            track("short", "fp-short", durationMs = 5 * 60 * 1_000L),
            track("no-fingerprint", null)
        )
        val cacheEntries = listOf(
            entry("matching", "fp-matching", analyzable = true),
            entry("stale", "fp-old", analyzable = true),
            entry("failure-marker", "fp-failure", analyzable = false),
            entry("hidden", "fp-hidden", analyzable = true),
            entry("short", "fp-short", analyzable = true)
        )

        val pending = PendingAnalysisPolicy.pendingTracks(tracks, cacheEntries)

        assertEquals(listOf("missing", "stale"), pending.map { it.uri })
    }

    @Test
    fun forcedReanalysisIncludesMatchingAndPreviouslyFailedCacheEntries() {
        val tracks = listOf(
            track("missing", "fp-missing"),
            track("matching", "fp-matching"),
            track("stale", "fp-current"),
            track("failure-marker", "fp-failure"),
            track("hidden", "fp-hidden", hidden = true),
            track("short", "fp-short", durationMs = 5 * 60 * 1_000L),
            track("no-fingerprint", null)
        )
        val cacheEntries = listOf(
            entry("matching", "fp-matching", analyzable = true),
            entry("stale", "fp-old", analyzable = true),
            entry("failure-marker", "fp-failure", analyzable = false),
            entry("hidden", "fp-hidden", analyzable = true),
            entry("short", "fp-short", analyzable = true)
        )

        val pending = PendingAnalysisPolicy.pendingTracks(
            tracks,
            cacheEntries,
            forceReanalysis = true
        )

        assertEquals(
            listOf("missing", "matching", "stale", "failure-marker"),
            pending.map { it.uri }
        )
    }

    private fun track(
        uri: String,
        fingerprint: String?,
        durationMs: Long = 30 * 60 * 1_000L,
        hidden: Boolean = false
    ) = PendingAnalysisTrack(uri, uri, durationMs, hidden, fingerprint)

    private fun entry(uri: String, fingerprint: String, analyzable: Boolean) =
        PendingAnalysisCacheEntry(uri, fingerprint, analyzable)
}

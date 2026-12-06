package io.github.mrlongnight.gainboy.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Builds the same fingerprint/cache snapshot used by the batch worker for the loaded visible library. */
internal class PendingAnalysisCounter(context: Context) {
    private val appContext = context.applicationContext

    suspend fun countPending(tracks: List<AudioLibraryTrack>): Int = withContext(Dispatchers.IO) {
        val cache = AudioAnalysisCacheRepository(appContext)
        val candidates = ArrayList<PendingAnalysisTrack>(tracks.size)
        val cacheEntries = ArrayList<PendingAnalysisCacheEntry>()

        for (track in tracks) {
            val uriKey = track.uri.toString()
            val fingerprint = if (track.durationMs >= PendingAnalysisPolicy.MIN_SET_DURATION_MS) {
                MediaStoreAudioFingerprintReader.read(appContext, track.uri)
            } else {
                null
            }
            candidates += PendingAnalysisTrack(
                uri = uriKey,
                title = track.title,
                durationMs = track.durationMs,
                hidden = false,
                sourceFingerprint = fingerprint?.cacheKey()
            )
            if (fingerprint != null) {
                cache.loudnessEntry(track.uri)?.let { entry ->
                    cacheEntries += PendingAnalysisCacheEntry(
                        uriKey,
                        entry.sourceFingerprint,
                        entry.analyzable
                    )
                }
            }
        }

        PendingAnalysisPolicy.pendingTracks(candidates, cacheEntries).size
    }
}

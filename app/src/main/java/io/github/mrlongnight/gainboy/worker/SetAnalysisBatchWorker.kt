package io.github.mrlongnight.gainboy.worker
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.mrlongnight.gainboy.R
import io.github.mrlongnight.gainboy.data.AudioAnalysisCacheRepository
import io.github.mrlongnight.gainboy.data.AudioLibraryRepository
import io.github.mrlongnight.gainboy.data.AudioLibraryTrack
import io.github.mrlongnight.gainboy.data.AudioSourceFingerprint
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.data.MediaStoreAudioFingerprintReader
import io.github.mrlongnight.gainboy.data.PendingAnalysisCacheEntry
import io.github.mrlongnight.gainboy.data.PendingAnalysisPolicy
import io.github.mrlongnight.gainboy.data.PendingAnalysisTrack
import io.github.mrlongnight.gainboy.dsp.SetAudioAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
/** Sequential full-library analysis. Each completed title is cached before the next starts. */
class SetAnalysisBatchWorker(
    context: Context,
    parameters: WorkerParameters
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val batchStartedAtMs = SystemClock.elapsedRealtime()
        val forceReanalysis = inputData.getBoolean(KEY_FORCE_REANALYSIS, false)
        SetAnalysisLogReporter.batchEvent(applicationContext, "started", "workId=" + id + " forceReanalysis=" + forceReanalysis)
        // Keeps the CPU awake while the screen is off.
        val wakeLock = (applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        wakeLock.setReferenceCounted(false)
        wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
        return try {
            runBatch(forceReanalysis, batchStartedAtMs)
        } catch (cancelled: CancellationException) {
            SetAnalysisLogReporter.batchEvent(applicationContext, "cancelled",
                "workId=" + id + " elapsedMs=" + (SystemClock.elapsedRealtime() - batchStartedAtMs))
            throw cancelled
        } catch (failure: Exception) {
            SetAnalysisLogReporter.batchFailure(applicationContext, "batch_execution", id.toString(), failure)
            Result.failure()
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }
    private suspend fun runBatch(forceReanalysis: Boolean, batchStartedAtMs: Long): Result {
        setForeground(createForegroundInfo("Bibliothek wird geprüft"))
        setProgress(progressData(0, 0, 0, "Bibliothek wird geprüft", 0, phase = PHASE_CHECKING))
        SetAnalysisLogReporter.batchEvent(applicationContext, "scan_started", "workId=" + id + " phase=library_fingerprint_cache_scan")
        val analysisPreferences = loadAnalysisPreferences()
        val hiddenUris = analysisPreferences.hiddenUris
        SetAnalysisLogReporter.batchEvent(
            applicationContext, "preferences_loaded",
            "workId=" + id + " hiddenUriCount=" + hiddenUris.size +
                " dspSettingsAvailable=" + (analysisPreferences.dspSettings != null)
        )
        val tracks = AudioLibraryRepository(applicationContext.contentResolver).loadTracks()
        SetAnalysisLogReporter.batchEvent(applicationContext, "library_loaded", "workId=" + id + " trackCount=" + tracks.size)
        val cache = try { AudioAnalysisCacheRepository(applicationContext) } catch (failure: Exception) { SetAnalysisLogReporter.batchFailure(applicationContext, "initialize_cache", id.toString(), failure); return Result.failure() }
        val candidates = ArrayList<PendingAnalysisTrack>(tracks.size)
        val cacheEntries = ArrayList<PendingAnalysisCacheEntry>()
        val pendingTrackByUri = HashMap<String, PendingTrack>()
        var hiddenTrackCount = 0; var shortTrackCount = 0
        var eligibleTrackCount = 0; var missingFingerprintCount = 0
        var missingCacheEntryCount = 0; var matchingCacheEntryCount = 0
        var staleCacheEntryCount = 0; var nonAnalyzableCacheEntryCount = 0
        for (track in tracks) {
            currentCoroutineContext().ensureActive()
            val uriKey = track.uri.toString()
            val hidden = uriKey in hiddenUris
            if (hidden) hiddenTrackCount++
            if (track.durationMs < PendingAnalysisPolicy.MIN_SET_DURATION_MS) shortTrackCount++
            val eligibleForAnalysis = !hidden && track.durationMs >= PendingAnalysisPolicy.MIN_SET_DURATION_MS
            if (eligibleForAnalysis) eligibleTrackCount++
            val fingerprint = if (eligibleForAnalysis) {
                try {
                    MediaStoreAudioFingerprintReader.read(applicationContext, track.uri)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, track.uri, source = "batch",
                        phase = "scan_source_fingerprint", failure = failure
                    )
                    null
                }
            } else null
            if (eligibleForAnalysis && fingerprint == null) {
                missingFingerprintCount++
                SetAnalysisLogReporter.analysisSkipped(
                    applicationContext, track.uri, source = "batch", reason = "source_fingerprint_unavailable"
                )
            }
            candidates += PendingAnalysisTrack(
                uri = uriKey,
                title = track.title,
                durationMs = track.durationMs,
                hidden = hidden,
                sourceFingerprint = fingerprint?.cacheKey()
            )
            if (fingerprint != null) {
                pendingTrackByUri[uriKey] = PendingTrack(track, fingerprint)
                val entry = try {
                    cache.loudnessEntry(track.uri)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(applicationContext, track.uri, "batch", "scan_cache_lookup", failure)
                    return Result.failure()
                }
                if (entry == null) {
                    missingCacheEntryCount++
                } else {
                    cacheEntries += PendingAnalysisCacheEntry(uriKey, entry.sourceFingerprint, entry.analyzable)
                    if (entry.sourceFingerprint == fingerprint.cacheKey()) {
                        matchingCacheEntryCount++
                        if (!entry.analyzable) {
                            nonAnalyzableCacheEntryCount++
                            SetAnalysisLogReporter.analysisSkipped(
                                applicationContext, track.uri, source = "batch", reason = "cached_not_analyzable"
                            )
                        } else {
                            SetAnalysisLogReporter.analysisSkipped(
                                applicationContext, track.uri, source = "batch", reason = "cache_current"
                            )
                        }
                    } else {
                        staleCacheEntryCount++
                    }
                }
            }
        }
        val pending = PendingAnalysisPolicy.pendingTracks(candidates, cacheEntries, forceReanalysis = forceReanalysis)
            .mapNotNull { pendingTrackByUri[it.uri] }
        val total = pending.size
        SetAnalysisLogReporter.batchEvent(
            applicationContext,
            "scan_complete",
            "workId=" + id + " libraryTracks=" + tracks.size + " hiddenTracks=" + hiddenTrackCount +
                " shortTracks=" + shortTrackCount + " eligibleTracks=" + eligibleTrackCount +
                " fingerprintedTracks=" + pendingTrackByUri.size + " missingFingerprints=" + missingFingerprintCount +
                " cacheEntries=" + cacheEntries.size + " cacheMissing=" + missingCacheEntryCount +
                " cacheMatched=" + matchingCacheEntryCount + " cacheFingerprintMismatch=" + staleCacheEntryCount +
                " cacheNotAnalyzable=" + nonAnalyzableCacheEntryCount + " pendingTracks=" + total +
                " forceReanalysis=" + forceReanalysis
        )
        if (total == 0) {
            val progress = progressData(0, 0, 100, "Alle Sets aktuell", 100, phase = PHASE_COMPLETE)
            setProgress(progress)
            SetAnalysisLogReporter.batchEvent(
                applicationContext,
                "completed",
                "workId=" + id + " status=no_pending_tracks libraryTracks=" + tracks.size + " elapsedMs=" +
                    (SystemClock.elapsedRealtime() - batchStartedAtMs)
            )
            return Result.success(progress)
        }
        var completed = 0; var succeeded = 0
        var failed = 0; var skipped = 0
        val progressThrottler = AnalysisProgressThrottler()
        for (item in pending) {
            currentCoroutineContext().ensureActive()
            SetAnalysisLogReporter.analysisStarted(
                applicationContext, item.track.uri, source = "batch",
                itemIndex = completed + 1, itemCount = total, durationMs = item.track.durationMs
            )
            setForeground(createForegroundInfo(item.track.title + " (" + (completed + 1) + "/" + total + ")"))
            try {
                val result = SetAudioAnalyzer().analyze(
                    applicationContext,
                    item.track.uri,
                    onProgress = { trackPercent, _ ->
                        if (progressThrottler.shouldPublish(trackPercent)) {
                            val overallPercent = ((completed * 100f + trackPercent) / total).toInt().coerceIn(0, 100)
                            setProgressAsync(
                                progressData(
                                    completed, total, overallPercent, item.track.title, trackPercent,
                                    succeeded = succeeded, failed = failed, phase = PHASE_RUNNING
                                )
                            )
                        }
                    },
                    onTelemetry = { event, snapshot ->
                        SetAnalysisLogReporter.analysisTelemetry(
                            applicationContext, item.track.uri, source = "batch",
                            event = event, snapshot = snapshot
                        )
                    }
                )
                val currentFingerprint = try {
                    MediaStoreAudioFingerprintReader.read(applicationContext, item.track.uri)
                } catch (failure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, item.track.uri, source = "batch",
                        phase = "verify_source_fingerprint", failure = failure
                    )
                    null
                }
                if (currentFingerprint == item.fingerprint) {
                    try {
                        cache.saveLoudness(item.track.uri, item.fingerprint, result)
                    } catch (cacheFailure: Exception) {
                        if (cacheFailure is CancellationException) throw cacheFailure
                        SetAnalysisLogReporter.cacheFailure(applicationContext, item.track.uri, "batch", "save_loudness", cacheFailure)
                        return Result.failure()
                    }
                    SetAnalysisLogReporter.cachePersisted(applicationContext, item.track.uri, "batch", "loudness")
                    SetAnalysisLogReporter.analysisSucceeded(applicationContext, item.track.uri, result, analysisPreferences.dspSettings, "batch")
                    try {
                        AnalysisFailureStore.clear(applicationContext, item.track.uri)
                    } catch (markerFailure: Exception) {
                        SetAnalysisLogReporter.cacheFailure(
                            applicationContext, item.track.uri, source = "batch", phase = "clear_failure_marker",
                            failure = markerFailure
                        )
                    }
                    succeeded++
                } else {
                    skipped++
                    SetAnalysisLogReporter.analysisSkipped(
                        applicationContext, item.track.uri, source = "batch",
                        reason = if (currentFingerprint == null) "source_fingerprint_unavailable" else "source_fingerprint_changed"
                    )
                }
            } catch (cancelled: CancellationException) {
                SetAnalysisLogReporter.analysisCancelled(applicationContext, item.track.uri, source = "batch")
                throw cancelled
            } catch (failure: Exception) {
                failed++
                val reason = failure.message?.take(MAX_FAILURE_MESSAGE_LENGTH) ?: failure.javaClass.simpleName
                SetAnalysisLogReporter.analysisFailed(
                    applicationContext, item.track.uri, reason, failure, source = "batch"
                )
                try {
                    AnalysisFailureStore.markNotAnalyzable(applicationContext, item.track.uri, reason)
                } catch (markerFailure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, item.track.uri, source = "batch", phase = "write_failure_marker",
                        failure = markerFailure
                    )
                }
                val currentFingerprint = try {
                    MediaStoreAudioFingerprintReader.read(applicationContext, item.track.uri)
                } catch (fingerprintFailure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, item.track.uri, source = "batch",
                        phase = "verify_failure_fingerprint", failure = fingerprintFailure
                    )
                    null
                }
                if (currentFingerprint == item.fingerprint) {
                    try {
                        cache.saveFailure(item.track.uri, item.fingerprint, reason)
                    } catch (cacheFailure: Exception) {
                        if (cacheFailure is CancellationException) throw cacheFailure
                        SetAnalysisLogReporter.cacheFailure(applicationContext, item.track.uri, "batch", "save_failure", cacheFailure)
                        return Result.failure()
                    }
                    SetAnalysisLogReporter.cachePersisted(applicationContext, item.track.uri, "batch", "failure")
                }
            }
            completed++
            setProgress(
                progressData(
                    completed, total, (completed * 100 / total).coerceIn(0, 100), item.track.title, 100,
                    succeeded = succeeded, failed = failed, phase = PHASE_RUNNING
                )
            )
        }
        val terminalPhase = if (failed > 0) PHASE_PARTIAL else PHASE_COMPLETE
        val finalProgress = progressData(
            completed, total, 100, pending.last().track.title, 100,
            succeeded = succeeded, failed = failed, phase = terminalPhase
        )
        SetAnalysisLogReporter.batchEvent(
            applicationContext,
            "completed",
            "workId=" + id + " status=" + terminalPhase + " completed=" + completed + " succeeded=" + succeeded +
                " failed=" + failed + " skipped=" + skipped + " total=" + total + " elapsedMs=" +
                (SystemClock.elapsedRealtime() - batchStartedAtMs)
        )
        return if (failed == total) Result.failure(finalProgress) else Result.success(finalProgress)
    }
    private suspend fun loadAnalysisPreferences(): AnalysisPreferences {
        val preferences = DspPreferencesRepository(applicationContext)
        return try {
            val hiddenUris = try {
                preferences.hiddenAudioUris.first().toSet()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                SetAnalysisLogReporter.batchFailure(
                    applicationContext, "read_hidden_uris", id.toString(), failure
                )
                emptySet()
            }
            val dspSettings = try {
                preferences.dspSettings.first()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                SetAnalysisLogReporter.batchFailure(
                    applicationContext, "read_dsp_settings", id.toString(), failure
                )
                null
            }
            AnalysisPreferences(hiddenUris, dspSettings)
        } finally {
            preferences.close()
        }
    }
    private fun progressData(
        completed: Int,
        total: Int,
        percent: Int,
        title: String,
        trackPercent: Int,
        succeeded: Int = 0,
        failed: Int = 0,
        phase: String = PHASE_RUNNING
    ) = workDataOf(
        KEY_PROGRESS_COMPLETED to completed,
        KEY_PROGRESS_TOTAL to total,
        KEY_PROGRESS_PERCENT to percent,
        KEY_PROGRESS_TITLE to title,
        KEY_PROGRESS_TRACK_PERCENT to trackPercent,
        KEY_PROGRESS_SUCCEEDED to succeeded,
        KEY_PROGRESS_FAILED to failed,
        KEY_PROGRESS_PHASE to phase
    )
    private fun createForegroundInfo(contentText: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Set-Analyse",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("GainBoy – Set-Analyse")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Abbrechen",
                cancelIntent
            )
            .build()
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return ForegroundInfo(NOTIFICATION_ID, notification, serviceType)
    }
    private data class PendingTrack(
        val track: AudioLibraryTrack,
        val fingerprint: AudioSourceFingerprint
    )
    private data class AnalysisPreferences(
        val hiddenUris: Set<String>,
        val dspSettings: io.github.mrlongnight.gainboy.dsp.model.DspSettings?
    )
    companion object {
        const val UNIQUE_WORK_NAME = "gainboy-set-analysis-batch"
        const val KEY_PROGRESS_COMPLETED = "batch_progress_completed"; const val KEY_PROGRESS_TOTAL = "batch_progress_total"
        const val KEY_PROGRESS_PERCENT = "batch_progress_percent"; const val KEY_PROGRESS_TITLE = "batch_progress_title"
        const val KEY_PROGRESS_TRACK_PERCENT = "batch_progress_track_percent"; const val KEY_PROGRESS_SUCCEEDED = "batch_progress_succeeded"
        const val KEY_PROGRESS_FAILED = "batch_progress_failed"; const val KEY_PROGRESS_PHASE = "batch_progress_phase"
        const val KEY_FORCE_REANALYSIS = "force_reanalysis"
        private const val PHASE_CHECKING = "checking"
        private const val PHASE_RUNNING = "running"
        private const val PHASE_COMPLETE = "complete"
        private const val PHASE_PARTIAL = "partial"
        private const val PHASE_FAILED = "failed"
        // Short tracks are songs rather than long-form DJ sets; exclude them from the batch.
        private const val NOTIFICATION_CHANNEL_ID = "set-analysis"
        private const val NOTIFICATION_ID = 2_104
        private const val MAX_FAILURE_MESSAGE_LENGTH = 256
        private const val WAKE_LOCK_TAG = "GainBoy:SetAnalysis"
        private const val WAKE_LOCK_TIMEOUT_MS = 12L * 60L * 60L * 1_000L
    }
}

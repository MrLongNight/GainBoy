package io.github.mrlongnight.gainboy.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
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
        setForeground(createForegroundInfo("Bibliothek wird geprüft"))
        val hiddenUris = loadHiddenUris()
        val tracks = AudioLibraryRepository(applicationContext.contentResolver).loadTracks()
        val cache = AudioAnalysisCacheRepository(applicationContext)
        val candidates = ArrayList<PendingAnalysisTrack>(tracks.size)
        val cacheEntries = ArrayList<PendingAnalysisCacheEntry>()
        val pendingTrackByUri = HashMap<String, PendingTrack>()

        for (track in tracks) {
            currentCoroutineContext().ensureActive()
            val uriKey = track.uri.toString()
            val hidden = uriKey in hiddenUris
            val fingerprint = if (!hidden && track.durationMs >= PendingAnalysisPolicy.MIN_SET_DURATION_MS) {
                MediaStoreAudioFingerprintReader.read(applicationContext, track.uri)
            } else {
                null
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
                cache.loudnessEntry(track.uri)?.let { entry ->
                    cacheEntries += PendingAnalysisCacheEntry(uriKey, entry.sourceFingerprint, entry.analyzable)
                }
            }
        }

        val pending = PendingAnalysisPolicy.pendingTracks(candidates, cacheEntries)
            .mapNotNull { pendingTrackByUri[it.uri] }
        val total = pending.size
        if (total == 0) {
            val progress = progressData(0, 0, 100, "Alle Sets analysiert", 100)
            setProgress(progress)
            return Result.success(progress)
        }

        var completed = 0
        for (item in pending) {
            currentCoroutineContext().ensureActive()
            setForeground(createForegroundInfo("${item.track.title} (${completed + 1}/$total)"))
            try {
                val result = SetAudioAnalyzer().analyze(applicationContext, item.track.uri) { trackPercent, _ ->
                    val overallPercent = ((completed * 100f + trackPercent) / total)
                        .toInt()
                        .coerceIn(0, 100)
                    setProgressAsync(
                        progressData(
                            completed,
                            total,
                            overallPercent,
                            item.track.title,
                            trackPercent
                        )
                    )
                }
                val currentFingerprint = MediaStoreAudioFingerprintReader.read(
                    applicationContext,
                    item.track.uri
                )
                if (currentFingerprint == item.fingerprint) {
                    try {
                        cache.saveLoudness(item.track.uri, item.fingerprint, result)
                        AnalysisFailureStore.clear(applicationContext, item.track.uri)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A failed cache write leaves this title pending for the next batch.
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val reason = failure.message?.take(MAX_FAILURE_MESSAGE_LENGTH)
                    ?: failure.javaClass.simpleName
                val currentFingerprint = MediaStoreAudioFingerprintReader.read(
                    applicationContext,
                    item.track.uri
                )
                if (currentFingerprint == item.fingerprint) {
                    AnalysisFailureStore.markNotAnalyzable(applicationContext, item.track.uri, reason)
                    try {
                        cache.saveFailure(item.track.uri, item.fingerprint, reason)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // The persistent failure marker is retained if Room is temporarily unavailable.
                    }
                }
            }

            completed++
            val progress = progressData(
                completed,
                total,
                (completed * 100 / total).coerceIn(0, 100),
                item.track.title,
                100
            )
            setProgress(progress)
        }

        return Result.success(progressData(completed, total, 100, pending.last().track.title, 100))
    }

    private suspend fun loadHiddenUris(): Set<String> {
        val preferences = DspPreferencesRepository(applicationContext)
        return try {
            preferences.hiddenAudioUris.first().toSet()
        } finally {
            preferences.close()
        }
    }

    private fun progressData(
        completed: Int,
        total: Int,
        percent: Int,
        title: String,
        trackPercent: Int
    ) = workDataOf(
        KEY_PROGRESS_COMPLETED to completed,
        KEY_PROGRESS_TOTAL to total,
        KEY_PROGRESS_PERCENT to percent,
        KEY_PROGRESS_TITLE to title,
        KEY_PROGRESS_TRACK_PERCENT to trackPercent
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

    companion object {
        const val UNIQUE_WORK_NAME = "gainboy-set-analysis-batch"
        const val KEY_PROGRESS_COMPLETED = "batch_progress_completed"
        const val KEY_PROGRESS_TOTAL = "batch_progress_total"
        const val KEY_PROGRESS_PERCENT = "batch_progress_percent"
        const val KEY_PROGRESS_TITLE = "batch_progress_title"
        const val KEY_PROGRESS_TRACK_PERCENT = "batch_progress_track_percent"

        // Short tracks are songs rather than long-form DJ sets; exclude them from the batch.

        private const val NOTIFICATION_CHANNEL_ID = "set-analysis"
        private const val NOTIFICATION_ID = 2_104
        private const val MAX_FAILURE_MESSAGE_LENGTH = 256
    }
}

/** KEEP prevents repeated taps from enqueuing overlapping full-library scans. */
object SetAnalysisBatchWork {
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<SetAnalysisBatchWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            SetAnalysisBatchWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(SetAnalysisBatchWorker.UNIQUE_WORK_NAME)
    }
}

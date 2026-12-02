package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.mrlongnight.gainboy.data.AudioAnalysisCacheRepository
import io.github.mrlongnight.gainboy.data.MediaStoreAudioFingerprintReader
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.worker.AnalysisFailureStore
import io.github.mrlongnight.gainboy.worker.SetAnalysisWorker
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Keeps set analysis bound to the active track and consults the persistent cache before decoding. */
internal class SetAnalysisController(
    context: Context,
    private val scope: CoroutineScope,
    private val onState: (String?, SetAnalysisResult?) -> Unit
) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)
    private val audioCache by lazy { AudioAnalysisCacheRepository(appContext) }
    private var job: Job? = null
    private var activeWorkId: UUID? = null
    private var nextGeneration = 0L
    private var observedUriKey: String? = null
    private val attemptedUriKeys = HashSet<String>()
    @Volatile private var activeGeneration = 0L
    @Volatile private var analyzedUriKey: String? = null

    fun analyze(uri: Uri?) = analyze(uri, allowWork = true)

    private fun analyze(uri: Uri?, allowWork: Boolean) {
        if (uri == null) {
            analyzedUriKey = null
            cancelJob()
            onState("Bitte zuerst einen Track laden", null)
            return
        }

        val requestKey = uri.toString()
        cancelJob()
        var shouldRunWork = allowWork
        val requestGeneration = ++nextGeneration
        activeGeneration = requestGeneration
        analyzedUriKey = requestKey

        job = scope.launch {
            try {
                onState("Set-Analyse wird vorbereitet", null)
                val fingerprint = MediaStoreAudioFingerprintReader.read(appContext, uri)
                val cachedEntry = try {
                    audioCache.loudnessEntry(uri)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }

                if (fingerprint != null && cachedEntry != null) {
                    if (cachedEntry.sourceFingerprint == fingerprint.cacheKey()) {
                        if (!isCurrentRequest(requestGeneration, requestKey)) return@launch
                        if (!cachedEntry.analyzable) {
                            attemptedUriKeys.add(requestKey)
                            onState(
                                "Datei nicht analysierbar: " +
                                    (cachedEntry.errorMessage ?: "Audioformat nicht unterstützt"),
                                null
                            )
                            return@launch
                        }
                        val cachedResult = audioCache.resultFrom(cachedEntry)
                        if (cachedResult != null) {
                            attemptedUriKeys.add(requestKey)
                            onState("Analyse aus Cache", cachedResult)
                            return@launch
                        }
                    } else {
                        // A changed source invalidates both its negative marker and prior attempt.
                        AnalysisFailureStore.clear(appContext, uri)
                        attemptedUriKeys.remove(requestKey)
                        shouldRunWork = true
                    }
                }

                if (AnalysisFailureStore.isNotAnalyzable(appContext, uri)) {
                    attemptedUriKeys.add(requestKey)
                    val reason = AnalysisFailureStore.reason(appContext, uri)
                    onState("Datei nicht analysierbar" + reason?.let { ": $it" }.orEmpty(), null)
                    return@launch
                }

                if (!shouldRunWork) {
                    onState("Analyse bereits versucht; kein Cache-Ergebnis verfügbar", null)
                    return@launch
                }
                if (!isCurrentRequest(requestGeneration, requestKey)) return@launch
                val request = OneTimeWorkRequestBuilder<SetAnalysisWorker>()
                    .setInputData(workDataOf(SetAnalysisWorker.KEY_URI to requestKey))
                    .build()
                activeWorkId = request.id
                val uniqueName = "set-analysis:" + Uri.encode(requestKey)
                workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)

                val completed = workManager.getWorkInfoByIdFlow(request.id)
                    .onEach { info ->
                        if (info != null && isCurrentRequest(requestGeneration, requestKey) &&
                            info.state == WorkInfo.State.RUNNING
                        ) {
                            val done = info.progress.getInt(SetAnalysisWorker.KEY_PROGRESS_COMPLETED, 0)
                            val total = info.progress.getInt(SetAnalysisWorker.KEY_PROGRESS_TOTAL, 0)
                            if (done > 0 && total > 0) onState("Analyse-Fenster $done/$total", null)
                        }
                    }
                    .first { info -> info?.state?.isFinished == true }

                if (!isCurrentRequest(requestGeneration, requestKey)) return@launch
                when (completed?.state) {
                    WorkInfo.State.SUCCEEDED -> {
                        attemptedUriKeys.add(requestKey)
                        publishWorkerResult(completed)
                    }
                    WorkInfo.State.FAILED -> onState("Analyse-Worker fehlgeschlagen", null)
                    WorkInfo.State.CANCELLED -> onState("Analyse abgebrochen", null)
                    else -> onState("Analyse konnte nicht abgeschlossen werden", null)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (isCurrentRequest(requestGeneration, requestKey)) {
                    onState("Analyse nicht verfügbar: " + (failure.message ?: "WorkManager-Fehler"), null)
                }
            } finally {
                // A stale request must never clear the Work ID of a newer analysis.
                if (activeGeneration == requestGeneration) {
                    job = null
                    activeWorkId = null
                }
            }
        }
    }

    /** Cancel and discard a result whenever the player moves to another track. */
    fun onTrackChanged(uri: Uri?, isPlaying: Boolean) {
        val uriKey = uri?.toString()
        if (uriKey != observedUriKey) {
            observedUriKey = uriKey
            if (SetAnalysisTrackPolicy.shouldCancel(analyzedUriKey, uriKey)) {
                analyzedUriKey = null
                cancelJob()
                onState(null, null)
            }
        }
        if (SetAnalysisTrackPolicy.shouldLoadAnalysis(uriKey, isPlaying, analyzedUriKey)) {
            analyze(uri, allowWork = SetAnalysisTrackPolicy.mayScheduleWork(uriKey, attemptedUriKeys))
        }
    }

    fun cancel() {
        analyzedUriKey = null
        cancelJob()
        onState("Analyse abgebrochen", null)
    }

    fun clear() {
        analyzedUriKey = null
        cancelJob()
        attemptedUriKeys.clear()
        observedUriKey = null
    }

    private fun publishWorkerResult(info: WorkInfo) {
        if (!info.outputData.getBoolean(SetAnalysisWorker.KEY_ANALYZABLE, false)) {
            val reason = info.outputData.getString(SetAnalysisWorker.KEY_STATUS) ?: "Audioformat nicht unterstützt"
            onState("Datei nicht analysierbar: $reason", null)
            return
        }
        val data = info.outputData
        onState(
            "Analyse abgeschlossen",
            SetAnalysisResult(
                estimatedLufs = data.getFloat(SetAnalysisWorker.KEY_ESTIMATED_LUFS, -120f),
                rmsDbfs = data.getFloat(SetAnalysisWorker.KEY_RMS_DBFS, -120f),
                peakDbfs = data.getFloat(SetAnalysisWorker.KEY_PEAK_DBFS, -120f),
                headroomDb = data.getFloat(SetAnalysisWorker.KEY_HEADROOM_DB, 0f),
                recommendedTrimDb = data.getFloat(SetAnalysisWorker.KEY_RECOMMENDED_TRIM_DB, 0f),
                samplesAnalyzed = data.getLong(SetAnalysisWorker.KEY_SAMPLES_ANALYZED, 0L),
                windowsAnalyzed = data.getInt(SetAnalysisWorker.KEY_WINDOWS_ANALYZED, 0),
                sampledSeconds = data.getFloat(SetAnalysisWorker.KEY_SAMPLED_SECONDS, 0f)
            )
        )
    }

    private fun cancelJob() {
        activeGeneration = ++nextGeneration
        activeWorkId?.let(workManager::cancelWorkById)
        activeWorkId = null
        job?.cancel()
        job = null
    }

    private fun isCurrentRequest(requestGeneration: Long, requestKey: String): Boolean =
        SetAnalysisTrackPolicy.mayPublish(
            activeGeneration,
            requestGeneration,
            analyzedUriKey,
            requestKey
        )
}

internal data class AutomaticTrimState(
    val trackUri: String? = null,
    val trimDb: Float = 0f
) {
    fun apply(trackUri: String, recommendedTrimDb: Float): AutomaticTrimState {
        if (this.trackUri == trackUri) return this
        val recommendation = if (recommendedTrimDb.isFinite()) recommendedTrimDb else 0f
        return copy(trackUri = trackUri, trimDb = recommendation)
    }

    fun resetForTrack(currentUri: String?): AutomaticTrimState =
        if (trackUri != null && trackUri != currentUri) copy(trackUri = null, trimDb = 0f) else this

    fun effectivePreGainDb(basePreGainDb: Float): Float =
        ((if (basePreGainDb.isFinite()) basePreGainDb else 0f) + trimDb).coerceIn(-12f, 12f)
}

internal object SetAnalysisTrackPolicy {
    fun shouldCancel(analysisUriKey: String?, currentUriKey: String?): Boolean =
        analysisUriKey != null && analysisUriKey != currentUriKey

    fun shouldLoadAnalysis(uriKey: String?, isPlaying: Boolean, activeUriKey: String?): Boolean =
        isPlaying && !uriKey.isNullOrBlank() && uriKey != activeUriKey

    fun mayScheduleWork(uriKey: String?, attemptedUriKeys: Set<String>): Boolean =
        !uriKey.isNullOrBlank() && uriKey !in attemptedUriKeys

    fun mayPublish(analysisUriKey: String?, requestUriKey: String?): Boolean =
        analysisUriKey != null && analysisUriKey == requestUriKey

    fun mayPublish(
        activeGeneration: Long,
        requestGeneration: Long,
        analysisUriKey: String?,
        requestUriKey: String?
    ): Boolean =
        activeGeneration == requestGeneration && mayPublish(analysisUriKey, requestUriKey)
}

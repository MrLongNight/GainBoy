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
import io.github.mrlongnight.gainboy.dsp.SetAnalysisMath
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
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
    @Volatile private var activeGeneration = 0L
    @Volatile private var analyzedUriKey: String? = null

    fun analyze(uri: Uri?) {
        if (uri == null) {
            analyzedUriKey = null
            cancelJob()
            onState("Bitte zuerst einen Track laden", null)
            return
        }

        val requestKey = uri.toString()
        cancelJob()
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
                            onState(
                                "Datei nicht analysierbar: " +
                                    (cachedEntry.errorMessage ?: "Audioformat nicht unterstützt"),
                                null
                            )
                            return@launch
                        }
                        val cachedResult = audioCache.resultFrom(cachedEntry)
                        if (cachedResult != null) {
                            onState(
                                if (cachedResult.loudnessApplicable) "Analyse aus Cache"
                                else "Lautheitsanalyse nicht anwendbar",
                                cachedResult
                            )
                            return@launch
                        }
                    } else {
                        // A changed source invalidates both its negative marker and prior attempt.
                        AnalysisFailureStore.clear(appContext, uri)
                    }
                }

                if (AnalysisFailureStore.isNotAnalyzable(appContext, uri)) {
                    val reason = AnalysisFailureStore.reason(appContext, uri)
                    onState("Datei nicht analysierbar" + reason?.let { ": $it" }.orEmpty(), null)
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
                            if (done > 0 && total == 100) onState("Analyse $done%", null)
                        }
                    }
                    .first { info -> info?.state?.isFinished == true }

                if (!isCurrentRequest(requestGeneration, requestKey)) return@launch
                when (completed?.state) {
                    WorkInfo.State.SUCCEEDED -> {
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
            analyze(uri)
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
        observedUriKey = null
    }

    private fun publishWorkerResult(info: WorkInfo) {
        if (!info.outputData.getBoolean(SetAnalysisWorker.KEY_ANALYZABLE, false)) {
            val reason = info.outputData.getString(SetAnalysisWorker.KEY_STATUS) ?: "Audioformat nicht unterstützt"
            onState("Datei nicht analysierbar: $reason", null)
            return
        }
        val data = info.outputData
        val loudnessApplicable = data.getBoolean(SetAnalysisWorker.KEY_LOUDNESS_APPLICABLE, false)
        onState(
            if (loudnessApplicable) "Analyse abgeschlossen" else "Lautheitsanalyse nicht anwendbar",
            SetAnalysisResult(
                integratedLufs = data.getFloat(SetAnalysisWorker.KEY_INTEGRATED_LUFS, -120f)
                    .takeIf { loudnessApplicable },
                maxPeakDbfs = data.getFloat(SetAnalysisWorker.KEY_MAX_PEAK_DBFS, -120f),
                durationMs = data.getLong(SetAnalysisWorker.KEY_DURATION_MS, 0L),
                samplesAnalyzed = data.getLong(SetAnalysisWorker.KEY_SAMPLES_ANALYZED, 0L),
                loudnessApplicable = loudnessApplicable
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
        val recommendation = if (recommendedTrimDb.isFinite()) {
            recommendedTrimDb.coerceIn(-12f, 18f)
        } else {
            0f
        }
        if (this.trackUri == trackUri && this.trimDb == recommendation) return this
        return copy(trackUri = trackUri, trimDb = recommendation)
    }

    fun applyAnalysis(
        trackUri: String?,
        result: SetAnalysisResult?,
        settings: DspSettings
    ): AutomaticTrimState {
        val uri = trackUri?.takeIf { it.isNotBlank() } ?: return this
        val analysis = result ?: return this
        val trimDb = SetAnalysisMath.calculateStaticTrimDb(
            analysis.integratedLufs,
            analysis.maxPeakDbfs,
            settings.targetLufs,
            settings.limiter.ceilingDbtp,
            settings.allowedLimiterGrDb
        )
        return apply(uri, trimDb)
    }

    fun applyAnalysis(state: PlayerUiState, settings: DspSettings): AutomaticTrimState =
        applyAnalysis(state.currentTrackUri, state.analysisResult, settings)

    fun resetForTrack(currentUri: String?): AutomaticTrimState =
        if (trackUri == currentUri) this else AutomaticTrimState(trackUri = currentUri)

    fun effectivePreGainDb(basePreGainDb: Float): Float =
        ((if (basePreGainDb.isFinite()) basePreGainDb else 0f) + trimDb).coerceIn(-12f, 18f)
}

internal object SetAnalysisTrackPolicy {
    fun shouldCancel(analysisUriKey: String?, currentUriKey: String?): Boolean =
        analysisUriKey != null && analysisUriKey != currentUriKey

    fun mayStartAnalysis(isPlaying: Boolean, notificationPermissionResolved: Boolean): Boolean =
        isPlaying && notificationPermissionResolved

    fun shouldLoadAnalysis(uriKey: String?, isPlaying: Boolean, activeUriKey: String?): Boolean =
        isPlaying && !uriKey.isNullOrBlank() && uriKey != activeUriKey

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

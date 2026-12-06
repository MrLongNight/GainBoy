package io.github.mrlongnight.gainboy.worker

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.mrlongnight.gainboy.data.AudioAnalysisCacheRepository
import io.github.mrlongnight.gainboy.data.AudioSourceFingerprint
import io.github.mrlongnight.gainboy.data.MediaStoreAudioFingerprintReader
import io.github.mrlongnight.gainboy.dsp.SetAudioAnalyzer
import kotlinx.coroutines.CancellationException

/**
 * Runs set decoding away from the player/UI lifecycle. Unsupported or corrupt files are
 * completed as non-analyzable results so a decoder exception never escapes into the app.
 */
class SetAnalysisWorker(
    context: Context,
    parameters: WorkerParameters
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val uriString = inputData.getString(KEY_URI)
        if (uriString.isNullOrBlank()) {
            SetAnalysisLogReporter.analysisNotStarted(applicationContext, "missing_uri")
            return Result.success(workDataOf(KEY_ANALYZABLE to false, KEY_STATUS to "Audio-URI fehlt"))
        }
        val uri = try {
            uriString.toUri()
        } catch (failure: Exception) {
            SetAnalysisLogReporter.analysisNotStarted(applicationContext, "invalid_uri", failure)
            return Result.success(workDataOf(KEY_ANALYZABLE to false, KEY_STATUS to "Audio-URI ist ungültig"))
        }

        SetAnalysisLogReporter.analysisStarted(applicationContext, uri, source = "single")
        var cache: AudioAnalysisCacheRepository? = null
        var sourceFingerprint: AudioSourceFingerprint? = null
        return try {
            cache = try {
                AudioAnalysisCacheRepository(applicationContext)
            } catch (failure: Exception) {
                SetAnalysisLogReporter.cacheFailure(
                    applicationContext, uri, source = "single", phase = "initialize", failure = failure
                )
                null
            }
            val initialFingerprint = try {
                MediaStoreAudioFingerprintReader.read(applicationContext, uri)
            } catch (failure: Exception) {
                SetAnalysisLogReporter.cacheFailure(
                    applicationContext, uri, source = "single", phase = "read_source_fingerprint", failure = failure
                )
                null
            }
            sourceFingerprint = initialFingerprint
            val dspSettings = SetAnalysisLogReporter.readDspSettings(applicationContext)
            val progressThrottler = AnalysisProgressThrottler()
            val result = SetAudioAnalyzer().analyze(
                applicationContext,
                uri,
                onProgress = { percent, _ ->
                    if (progressThrottler.shouldPublish(percent)) {
                        setProgressAsync(
                            workDataOf(
                                KEY_PROGRESS_COMPLETED to percent,
                                KEY_PROGRESS_TOTAL to 100
                            )
                        )
                    }
                },
                onTelemetry = { event, snapshot ->
                    SetAnalysisLogReporter.analysisTelemetry(
                        applicationContext, uri, source = "single", event = event, snapshot = snapshot
                    )
                }
            )

            val currentFingerprint = try {
                MediaStoreAudioFingerprintReader.read(applicationContext, uri)
            } catch (failure: Exception) {
                SetAnalysisLogReporter.cacheFailure(
                    applicationContext, uri, source = "single", phase = "verify_source_fingerprint", failure = failure
                )
                null
            }
            if (initialFingerprint != null && currentFingerprint == initialFingerprint) {
                try {
                    cache?.saveLoudness(uri, initialFingerprint, result)
                } catch (failure: Exception) {
                    if (failure is CancellationException) throw failure
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, uri, source = "single", phase = "save_loudness", failure = failure
                    )
                }
                try {
                    AnalysisFailureStore.clear(applicationContext, uri)
                } catch (failure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, uri, source = "single", phase = "clear_failure_marker", failure = failure
                    )
                }
            } else {
                SetAnalysisLogReporter.analysisSkipped(
                    applicationContext,
                    uri,
                    source = "single",
                    reason = if (sourceFingerprint == null) "source_fingerprint_unavailable" else "source_fingerprint_changed"
                )
            }
            SetAnalysisLogReporter.analysisSucceeded(
                applicationContext, uri, result, dspSettings, source = "single"
            )
            Result.success(
                workDataOf(
                    KEY_ANALYZABLE to true,
                    KEY_STATUS to if (result.loudnessApplicable) {
                        "Analyse abgeschlossen"
                    } else {
                        "Lautheitsanalyse nicht anwendbar"
                    },
                    KEY_LOUDNESS_APPLICABLE to result.loudnessApplicable,
                    KEY_INTEGRATED_LUFS to (result.integratedLufs ?: -120f),
                    KEY_MAX_PEAK_DBFS to result.maxPeakDbfs,
                    KEY_DURATION_MS to result.durationMs,
                    KEY_SAMPLES_ANALYZED to result.samplesAnalyzed
                )
            )
        } catch (cancelled: CancellationException) {
            SetAnalysisLogReporter.analysisCancelled(applicationContext, uri, source = "single")
            throw cancelled
        } catch (failure: Exception) {
            val reason = failure.message?.take(MAX_FAILURE_MESSAGE_LENGTH)
                ?: failure.javaClass.simpleName
            SetAnalysisLogReporter.analysisFailed(
                applicationContext, uri, reason, failure, source = "single"
            )
            try {
                AnalysisFailureStore.markNotAnalyzable(applicationContext, uri, reason)
            } catch (markerFailure: Exception) {
                SetAnalysisLogReporter.cacheFailure(
                    applicationContext, uri, source = "single", phase = "write_failure_marker", failure = markerFailure
                )
            }
            val knownFingerprint = sourceFingerprint
            if (cache != null && knownFingerprint != null) {
                val currentFingerprint = try {
                    MediaStoreAudioFingerprintReader.read(applicationContext, uri)
                } catch (fingerprintFailure: Exception) {
                    SetAnalysisLogReporter.cacheFailure(
                        applicationContext, uri, source = "single",
                        phase = "verify_failure_fingerprint", failure = fingerprintFailure
                    )
                    null
                }
                if (currentFingerprint == knownFingerprint) {
                    try {
                        cache?.saveFailure(uri, knownFingerprint, reason)
                    } catch (cacheFailure: Exception) {
                        if (cacheFailure is CancellationException) throw cacheFailure
                        SetAnalysisLogReporter.cacheFailure(
                            applicationContext, uri, source = "single", phase = "save_failure", failure = cacheFailure
                        )
                    }
                }
            }
            Result.success(workDataOf(KEY_ANALYZABLE to false, KEY_STATUS to reason))
        }
    }

    companion object {
        const val KEY_URI = "analysis_uri"
        const val KEY_ANALYZABLE = "analysis_analyzable"
        const val KEY_STATUS = "analysis_status"
        const val KEY_PROGRESS_COMPLETED = "analysis_progress_completed"
        const val KEY_PROGRESS_TOTAL = "analysis_progress_total"
        const val KEY_LOUDNESS_APPLICABLE = "analysis_loudness_applicable"
        const val KEY_INTEGRATED_LUFS = "analysis_integrated_lufs"
        const val KEY_MAX_PEAK_DBFS = "analysis_max_peak_dbfs"
        const val KEY_DURATION_MS = "analysis_duration_ms"
        const val KEY_SAMPLES_ANALYZED = "analysis_samples_analyzed"
        private const val MAX_FAILURE_MESSAGE_LENGTH = 256
    }
}

/** Persistent marker for files whose decoder/format cannot be analyzed safely. */
internal object AnalysisFailureStore {
    private const val PREFERENCES_NAME = "gainboy_analysis_failures"
    private const val NOT_ANALYZABLE_PREFIX = "not_analyzable:"
    private const val REASON_PREFIX = "reason:"

    fun isNotAnalyzable(context: Context, uri: Uri): Boolean =
        preferences(context).getBoolean(key(NOT_ANALYZABLE_PREFIX, uri), false)

    fun reason(context: Context, uri: Uri): String? =
        preferences(context).getString(key(REASON_PREFIX, uri), null)

    fun markNotAnalyzable(context: Context, uri: Uri, reason: String) {
        preferences(context).edit {
            putBoolean(key(NOT_ANALYZABLE_PREFIX, uri), true)
            putString(key(REASON_PREFIX, uri), reason.take(256))
        }
    }

    fun clear(context: Context, uri: Uri) {
        preferences(context).edit {
            remove(key(NOT_ANALYZABLE_PREFIX, uri))
            remove(key(REASON_PREFIX, uri))
        }
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private fun key(prefix: String, uri: Uri): String = prefix + Uri.encode(uri.toString())
}

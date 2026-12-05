package io.github.mrlongnight.gainboy.worker

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.mrlongnight.gainboy.data.AudioAnalysisCacheRepository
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
            ?: return Result.success(
                workDataOf(
                    KEY_ANALYZABLE to false,
                    KEY_STATUS to "Audio-URI fehlt"
                )
            )
        val uri = runCatching { uriString.toUri() }.getOrNull()
            ?: return Result.success(
                workDataOf(
                    KEY_ANALYZABLE to false,
                    KEY_STATUS to "Audio-URI ist ungültig"
                )
            )

        val cache = try {
            AudioAnalysisCacheRepository(applicationContext)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val sourceFingerprint = MediaStoreAudioFingerprintReader.read(applicationContext, uri)
        val dspSettings = SetAnalysisLogReporter.readDspSettings(applicationContext)
        return try {
            val progressThrottler = AnalysisProgressThrottler()
            val result = SetAudioAnalyzer().analyze(applicationContext, uri) { percent, _ ->
                if (progressThrottler.shouldPublish(percent)) {
                    setProgressAsync(
                        workDataOf(
                            KEY_PROGRESS_COMPLETED to percent,
                            KEY_PROGRESS_TOTAL to 100
                        )
                    )
                }
            }
            SetAnalysisLogReporter.analysisSucceeded(applicationContext, uri, result, dspSettings)
            AnalysisFailureStore.clear(applicationContext, uri)
            if (cache != null && sourceFingerprint != null &&
                MediaStoreAudioFingerprintReader.read(applicationContext, uri) == sourceFingerprint
            ) {
                try {
                    cache.saveLoudness(uri, sourceFingerprint, result)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Analysis remains successful if the optional Room cache is unavailable.
                }
            }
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
            throw cancelled
        } catch (failure: Exception) {
            val reason = failure.message?.take(MAX_FAILURE_MESSAGE_LENGTH)
                ?: failure.javaClass.simpleName
            SetAnalysisLogReporter.analysisFailed(applicationContext, uri, reason)
            AnalysisFailureStore.markNotAnalyzable(applicationContext, uri, reason)
            if (cache != null && sourceFingerprint != null &&
                MediaStoreAudioFingerprintReader.read(applicationContext, uri) == sourceFingerprint
            ) {
                try {
                    cache.saveFailure(uri, sourceFingerprint, reason)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the existing SharedPreferences failure marker as a fallback.
                }
            }
            Result.success(
                workDataOf(
                    KEY_ANALYZABLE to false,
                    KEY_STATUS to reason
                )
            )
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

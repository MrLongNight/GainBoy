package io.github.mrlongnight.gainboy.worker

import android.content.Context
import android.net.Uri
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
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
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
        return try {
            val result = SetAudioAnalyzer().analyze(applicationContext, uri) { completed, total ->
                setProgressAsync(
                    workDataOf(
                        KEY_PROGRESS_COMPLETED to completed,
                        KEY_PROGRESS_TOTAL to total
                    )
                )
            }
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
                    KEY_STATUS to "Analyse abgeschlossen",
                    KEY_ESTIMATED_LUFS to result.estimatedLufs,
                    KEY_RMS_DBFS to result.rmsDbfs,
                    KEY_PEAK_DBFS to result.peakDbfs,
                    KEY_HEADROOM_DB to result.headroomDb,
                    KEY_RECOMMENDED_TRIM_DB to result.recommendedTrimDb,
                    KEY_SAMPLES_ANALYZED to result.samplesAnalyzed,
                    KEY_WINDOWS_ANALYZED to result.windowsAnalyzed,
                    KEY_SAMPLED_SECONDS to result.sampledSeconds
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val reason = failure.message?.take(MAX_FAILURE_MESSAGE_LENGTH)
                ?: failure.javaClass.simpleName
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
        const val KEY_ESTIMATED_LUFS = "analysis_estimated_lufs"
        const val KEY_RMS_DBFS = "analysis_rms_dbfs"
        const val KEY_PEAK_DBFS = "analysis_peak_dbfs"
        const val KEY_HEADROOM_DB = "analysis_headroom_db"
        const val KEY_RECOMMENDED_TRIM_DB = "analysis_recommended_trim_db"
        const val KEY_SAMPLES_ANALYZED = "analysis_samples_analyzed"
        const val KEY_WINDOWS_ANALYZED = "analysis_windows_analyzed"
        const val KEY_SAMPLED_SECONDS = "analysis_sampled_seconds"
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
        preferences(context).edit()
            .putBoolean(key(NOT_ANALYZABLE_PREFIX, uri), true)
            .putString(key(REASON_PREFIX, uri), reason.take(256))
            .apply()
    }

    fun clear(context: Context, uri: Uri) {
        preferences(context).edit()
            .remove(key(NOT_ANALYZABLE_PREFIX, uri))
            .remove(key(REASON_PREFIX, uri))
            .apply()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private fun key(prefix: String, uri: Uri): String = prefix + Uri.encode(uri.toString())
}

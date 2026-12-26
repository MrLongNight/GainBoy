package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import io.github.mrlongnight.gainboy.data.AudioAnalysisCacheRepository
import io.github.mrlongnight.gainboy.data.MediaStoreAudioFingerprintReader
import io.github.mrlongnight.gainboy.data.PipelineLog
import io.github.mrlongnight.gainboy.dsp.SetAnalysisMath
import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Reads only the current track's fingerprint-matched cache entry; playback never starts analysis. */
internal class SetAnalysisController(
    context: Context,
    private val scope: CoroutineScope,
    private val onState: (Uri?, String?, SetAnalysisResult?) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioCache by lazy { AudioAnalysisCacheRepository(appContext) }
    private var job: Job? = null
    private var nextGeneration = 0L
    private var observedUriKey: String? = null
    @Volatile private var activeGeneration = 0L

    fun onTrackChanged(uri: Uri?) {
        val uriKey = uri?.toString()
        if (!SetAnalysisTrackPolicy.shouldLookupCache(uriKey, observedUriKey)) return
        observedUriKey = uriKey
        val requestGeneration = ++nextGeneration
        activeGeneration = requestGeneration
        job?.cancel()

        if (uri == null) {
            logCacheEvent(null, "no_track")
            onState(null, "Nicht analysiert", null)
            job = null
            return
        }
        val requestUriKey = uri.toString()
        logCacheEvent(uri, "started")

        job = scope.launch {
            try {
                val fingerprint = MediaStoreAudioFingerprintReader.read(appContext, uri)
                if (!isCurrentRequest(requestGeneration, requestUriKey)) return@launch
                if (fingerprint == null) {
                    logCacheEvent(uri, "miss", "reason=fingerprint_unavailable")
                    onState(uri, "Nicht analysiert", null)
                    return@launch
                }

                val cachedEntry = audioCache.loudnessEntry(uri)
                if (!isCurrentRequest(requestGeneration, requestUriKey)) return@launch
                if (cachedEntry == null) {
                    logCacheEvent(uri, "miss", "reason=cache_entry_missing")
                    onState(uri, "Nicht analysiert", null)
                    return@launch
                }
                if (cachedEntry.sourceFingerprint != fingerprint.cacheKey()) {
                    logCacheEvent(uri, "miss", "reason=fingerprint_mismatch")
                    onState(uri, "Nicht analysiert", null)
                    return@launch
                }
                if (!cachedEntry.analyzable) {
                    logCacheEvent(uri, "miss", "reason=previously_not_analyzable")
                    onState(uri, "Nicht analysiert", null)
                    return@launch
                }

                val cachedResult = audioCache.resultFrom(cachedEntry)
                if (!isCurrentRequest(requestGeneration, requestUriKey)) return@launch
                if (cachedResult == null) {
                    logCacheEvent(uri, "miss", "reason=cached_result_missing")
                    onState(uri, "Nicht analysiert", null)
                } else if (!cachedResult.loudnessApplicable) {
                    logCacheEvent(uri, "miss", "reason=loudness_not_applicable")
                    onState(uri, "Nicht analysiert", null)
                } else {
                    logCacheEvent(uri, "hit")
                    onState(uri, "Analysiert", cachedResult)
                }
            } catch (cancelled: CancellationException) {
                logCacheEvent(uri, "cancelled")
                throw cancelled
            } catch (failure: Exception) {
                logCacheEvent(uri, "failure", PipelineLog.formatFailure(failure))
                if (isCurrentRequest(requestGeneration, requestUriKey)) {
                    onState(uri, "Nicht analysiert", null)
                }
            } finally {
                if (activeGeneration == requestGeneration) job = null
            }
        }
    }

    private fun logCacheEvent(uri: Uri?, status: String, details: String = "") {
        val event = "analysis=cache_lookup status=" + status +
            " uriScheme=" + (uri?.scheme ?: "unknown") +
            " uriHash=" + (uri?.let { PipelineLog.uriHash(it.toString()) } ?: "unknown")
        runCatching { PipelineLog.record(appContext, event + if (details.isBlank()) "" else " " + details) }
    }

    fun clear() {
        activeGeneration = ++nextGeneration
        job?.cancel()
        job = null
        observedUriKey = null
    }

    private fun isCurrentRequest(requestGeneration: Long, requestUriKey: String): Boolean =
        SetAnalysisTrackPolicy.mayPublish(
            activeGeneration,
            requestGeneration,
            observedUriKey,
            requestUriKey
        )
}

internal fun formatSetAnalysisStatus(result: SetAnalysisResult?, trimDb: Float): String {
    if (result == null || !result.loudnessApplicable) return "Nicht analysiert"
    val integratedLufs = result.integratedLufs ?: return "Nicht analysiert"
    val lufsText = String.format(Locale.GERMANY, "%.1f", integratedLufs).replace('-', '−')
    val peakText = String.format(Locale.GERMANY, "%+.1f", result.maxPeakDbfs).replace('-', '−')
    val gainText = String.format(Locale.GERMANY, "%+.1f", trimDb).replace('-', '−')
    return "Analysiert ($lufsText LUFS, Peak $peakText dBFS, Gain $gainText dB)"
}

internal data class AutomaticTrimState(
    val trackUri: String? = null,
    val trimDb: Float = 0f
) {
    fun apply(trackUri: String, recommendedTrimDb: Float): AutomaticTrimState {
        val recommendation = if (recommendedTrimDb.isFinite()) {
            GainPolicy.clampTrimDb(recommendedTrimDb)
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
            // The analysed peak leaves rare peaks up to 2.5 dB higher to the limiter.
            if (settings.limiter.enabled) analysis.maxPeakDbfs else analysis.maxPeakDbfs + 2.5f,
            settings.targetLufs,
            // Without the limiter nothing catches peaks: stay below full scale.
            if (settings.limiter.enabled) settings.limiter.ceilingDbtp else 0f,
            if (settings.limiter.enabled) settings.allowedLimiterGrDb else 0f,
            preGainDb = GainPolicy.PRE_GAIN_DB
        )
        return apply(uri, trimDb)
    }

    fun applyAnalysis(state: PlayerUiState, settings: DspSettings): AutomaticTrimState =
        applyAnalysis(state.currentTrackUri, state.analysisResult, settings)

    fun resetForTrack(currentUri: String?): AutomaticTrimState =
        if (trackUri == currentUri) this else AutomaticTrimState(trackUri = currentUri)

    fun effectivePreGainDb(basePreGainDb: Float): Float =
        GainPolicy.clampTotalGainDb((if (basePreGainDb.isFinite()) basePreGainDb else 0f) + trimDb)
}

internal object SetAnalysisTrackPolicy {
    fun shouldLookupCache(uriKey: String?, observedUriKey: String?): Boolean =
        uriKey != observedUriKey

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

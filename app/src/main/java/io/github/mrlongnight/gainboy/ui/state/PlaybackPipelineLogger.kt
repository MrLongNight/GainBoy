package io.github.mrlongnight.gainboy.ui.state

import android.os.SystemClock
import io.github.mrlongnight.gainboy.dsp.SetAnalysisGainDiagnostics
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/** Collects playback events and 1-Hz limiter samples outside the audio-processing thread. */
internal class PlaybackPipelineLogger(
    private val writeEvent: (String) -> Unit,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var analyzedUri: String? = null
    private var analysisResult: SetAnalysisResult? = null
    private var observedUri: String? = null
    private var hasObservedUri = false
    private var lastTrimDb = 0f
    private var lastPreGainDb = 0f
    private var lastBoundary: String? = null
    private var hasLoggedTrim = false
    private var limiterWindowStartMs: Long? = null
    private var maxLimiterReductionDb = 0f
    private var lastLoggedLimiterReductionDb: Float? = null

    /** Called after the fingerprint-matched cache lookup, so the result belongs to this URI. */
    fun onTrackAnalysis(uri: String?, result: SetAnalysisResult?) {
        analyzedUri = uri
        analysisResult = result?.takeIf { it.loudnessApplicable }
        resetLimiterWindow()
        if (uri == null) return
        writeEvent(
            "playback=track_changed uriHash=" + hashUri(uri) +
                " analyzed=" + (analysisResult != null)
        )
    }

    /** Called by PlayerViewModel's existing 250-ms polling loop; never called by DSP callbacks. */
    fun onPlaybackSnapshot(
        uri: String?,
        trimDb: Float,
        settings: DspSettings,
        isPlaying: Boolean,
        meteringActive: Boolean,
        limiterReductionDb: Float
    ) {
        if (!hasObservedUri || uri != observedUri) {
            observedUri = uri
            hasObservedUri = true
            hasLoggedTrim = false
            resetLimiterWindow()
        }
        if (uri == null) {
            resetLimiterWindow()
            return
        }
        val safeTrim = trimDb.takeIf { it.isFinite() } ?: 0f
        val safePreGain = settings.preGainDb.takeIf { it.isFinite() } ?: 0f
        val matchingAnalysis = analysisResult.takeIf { analyzedUri == uri }
        val boundary = matchingAnalysis?.let {
            SetAnalysisGainDiagnostics.activeLimit(it.integratedLufs, it.maxPeakDbfs, settings)
        }
        if (!hasLoggedTrim ||
            abs(safeTrim - lastTrimDb) > DB_EPSILON ||
            abs(safePreGain - lastPreGainDb) > DB_EPSILON ||
            boundary != lastBoundary
        ) {
            writeEvent(
                "playback=trim_changed uriHash=" + hashUri(uri) +
                    " trimDb=" + decimal(safeTrim) +
                    " preGainDb=" + decimal(safePreGain) +
                    " boundary=" + (boundary ?: "unknown")
            )
            lastTrimDb = safeTrim
            lastPreGainDb = safePreGain
            lastBoundary = boundary
            hasLoggedTrim = true
        }
        if (!isPlaying || !meteringActive) {
            resetLimiterWindow()
            return
        }
        val now = elapsedRealtimeMs()
        val reduction = limiterReductionDb.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val start = limiterWindowStartMs
        if (start == null) {
            limiterWindowStartMs = now
            maxLimiterReductionDb = reduction
            return
        }
        maxLimiterReductionDb = max(maxLimiterReductionDb, reduction)
        if (now - start >= LIMITER_SAMPLE_INTERVAL_MS) {
            val previousLogged = lastLoggedLimiterReductionDb
            if (maxLimiterReductionDb >= MIN_LOGGED_LIMITER_REDUCTION_DB &&
                (previousLogged == null ||
                    abs(maxLimiterReductionDb - previousLogged) >= LIMITER_CHANGE_EPSILON_DB)
            ) {
                writeEvent("playback=limiter_reduction maxSinceLastSampleDb=" + decimal(maxLimiterReductionDb))
                lastLoggedLimiterReductionDb = maxLimiterReductionDb
            }
            limiterWindowStartMs = now
            maxLimiterReductionDb = reduction
        }
    }

    private fun resetLimiterWindow() {
        limiterWindowStartMs = null
        maxLimiterReductionDb = 0f
        lastLoggedLimiterReductionDb = null
    }

    private fun decimal(value: Float): String = String.format(Locale.US, "%.2f", value)

    private fun hashUri(uri: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uri.toByteArray(StandardCharsets.UTF_8))
        val alphabet = "0123456789abcdef"
        return digest.take(HASH_BYTES).joinToString("") { byte ->
            val value = byte.toInt() and 0xFF
            alphabet[value ushr 4].toString() + alphabet[value and 0x0F]
        }
    }

    private companion object {
        const val HASH_BYTES = 8
        const val DB_EPSILON = 0.01f
        const val LIMITER_SAMPLE_INTERVAL_MS = 1_000L
        const val MIN_LOGGED_LIMITER_REDUCTION_DB = 0.10f
        const val LIMITER_CHANGE_EPSILON_DB = 0.10f
    }
}

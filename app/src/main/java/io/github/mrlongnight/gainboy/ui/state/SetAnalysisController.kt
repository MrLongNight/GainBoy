package io.github.mrlongnight.gainboy.ui.state

import android.content.Context
import android.net.Uri
import io.github.mrlongnight.gainboy.dsp.SetAudioAnalyzer
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.UnsupportedAudioFormatException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Keeps a long-running set analysis bound to the track and request that started it. */
internal class SetAnalysisController(
    context: Context,
    private val scope: CoroutineScope,
    private val onState: (String?, SetAnalysisResult?) -> Unit
) {
    private val appContext = context.applicationContext
    private var job: Job? = null
    private var nextGeneration = 0L
    @Volatile private var activeGeneration = 0L
    @Volatile private var analyzedUriKey: String? = null

    fun analyze(uri: Uri?) {
        if (uri == null) {
            analyzedUriKey = null
            cancelJob()
            onState("Bitte zuerst einen Track laden", null)
            return
        }

        analyzedUriKey = null
        cancelJob()
        val requestKey = uri.toString()
        val requestGeneration = ++nextGeneration
        activeGeneration = requestGeneration
        analyzedUriKey = requestKey

        job = scope.launch {
            try {
                if (isCurrentRequest(requestGeneration, requestKey)) {
                    onState("Set-Analyse wird vorbereitet", null)
                }
                val result = SetAudioAnalyzer().analyze(appContext, uri) { completed, total ->
                    if (isCurrentRequest(requestGeneration, requestKey)) {
                        onState("Analyse-Fenster $completed/$total", null)
                    }
                }
                if (isCurrentRequest(requestGeneration, requestKey)) {
                    onState("Analyse abgeschlossen", result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unsupported: UnsupportedAudioFormatException) {
                if (isCurrentRequest(requestGeneration, requestKey)) {
                    onState(unsupported.message ?: "Audioformat nicht unterstützt", null)
                }
            } catch (error: Exception) {
                if (isCurrentRequest(requestGeneration, requestKey)) {
                    onState("Analyse fehlgeschlagen: " + (error.message ?: "Unbekannter Fehler"), null)
                }
            } finally {
                // A stale request must never clear the Job reference of a newer analysis.
                if (activeGeneration == requestGeneration) job = null
            }
        }
    }

    /** Cancel and discard a result whenever the player moves to another track. */
    fun onTrackChanged(uri: Uri?) {
        if (SetAnalysisTrackPolicy.shouldCancel(analyzedUriKey, uri?.toString())) {
            analyzedUriKey = null
            cancelJob()
            onState(null, null)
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
    }

    private fun cancelJob() {
        activeGeneration = ++nextGeneration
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

internal object SetAnalysisTrackPolicy {
    fun shouldCancel(analysisUriKey: String?, currentUriKey: String?): Boolean =
        analysisUriKey != null && analysisUriKey != currentUriKey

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

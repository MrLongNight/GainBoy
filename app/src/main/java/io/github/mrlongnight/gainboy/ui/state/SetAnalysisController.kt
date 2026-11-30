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

/** Keeps a long-running set analysis bound to the track that started it. */
internal class SetAnalysisController(
    context: Context,
    private val scope: CoroutineScope,
    private val onState: (String?, SetAnalysisResult?) -> Unit
) {
    private val appContext = context.applicationContext
    private var job: Job? = null
    private var analyzedUriKey: String? = null

    fun analyze(uri: Uri?) {
        if (uri == null) {
            cancelJob()
            analyzedUriKey = null
            onState("Bitte zuerst einen Track laden", null)
            return
        }
        cancelJob()
        val requestKey = uri.toString()
        analyzedUriKey = requestKey
        job = scope.launch {
            onState("Set-Analyse wird vorbereitet", null)
            try {
                val result = SetAudioAnalyzer().analyze(appContext, uri) { completed, total ->
                    if (SetAnalysisTrackPolicy.mayPublish(analyzedUriKey, requestKey)) {
                        onState("Analyse-Fenster $completed/$total", null)
                    }
                }
                if (SetAnalysisTrackPolicy.mayPublish(analyzedUriKey, requestKey)) {
                    onState("Analyse abgeschlossen", result)
                }
                job = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unsupported: UnsupportedAudioFormatException) {
                if (SetAnalysisTrackPolicy.mayPublish(analyzedUriKey, requestKey)) {
                    onState(unsupported.message ?: "Audioformat nicht unterstützt", null)
                }
                job = null
            } catch (error: Exception) {
                if (SetAnalysisTrackPolicy.mayPublish(analyzedUriKey, requestKey)) {
                    onState("Analyse fehlgeschlagen: " + (error.message ?: "Unbekannter Fehler"), null)
                }
                job = null
            }
        }
    }

    /** Cancel and discard a result whenever the player moves to another track. */
    fun onTrackChanged(uri: Uri?) {
        if (SetAnalysisTrackPolicy.shouldCancel(analyzedUriKey, uri?.toString())) {
            cancelJob()
            analyzedUriKey = null
            onState(null, null)
        }
    }

    fun cancel() {
        cancelJob()
        analyzedUriKey = null
        onState("Analyse abgebrochen", null)
    }

    fun clear() {
        cancelJob()
        analyzedUriKey = null
    }

    private fun cancelJob() {
        job?.cancel()
        job = null
    }
}

internal object SetAnalysisTrackPolicy {
    fun shouldCancel(analysisUriKey: String?, currentUriKey: String?): Boolean =
        analysisUriKey != null && analysisUriKey != currentUriKey

    fun mayPublish(analysisUriKey: String?, requestUriKey: String?): Boolean =
        analysisUriKey != null && analysisUriKey == requestUriKey
}

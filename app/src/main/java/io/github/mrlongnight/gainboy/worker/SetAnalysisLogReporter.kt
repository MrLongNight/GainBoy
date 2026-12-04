package io.github.mrlongnight.gainboy.worker

import android.content.Context
import android.net.Uri
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.data.PipelineLog
import io.github.mrlongnight.gainboy.dsp.SetAnalysisGainDiagnostics
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.SetAnalysisDiagnostics
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Builds and enqueues analysis log records from WorkManager threads, never from the audio thread. */
internal object SetAnalysisLogReporter {
    suspend fun readDspSettings(context: Context): DspSettings? {
        val repository = DspPreferencesRepository(context)
        return try {
            repository.dspSettings.first()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            repository.close()
        }
    }

    fun analysisSucceeded(context: Context, uri: Uri, result: SetAnalysisResult, settings: DspSettings?) {
        val diagnostics = result.diagnostics ?: return
        val enriched = settings?.let { SetAnalysisGainDiagnostics.attach(diagnostics, it) } ?: diagnostics
        runCatching { PipelineLog.record(context, formatSuccess(uri, enriched)) }
    }

    fun analysisFailed(context: Context, uri: Uri, reason: String) {
        val safeReason = reason.replace('\n', ' ').replace('\r', ' ').take(MAX_REASON_LENGTH)
        val event = "analysis=failure uriScheme=" + (uri.scheme ?: "unknown") +
            " uriHash=" + uriHash(uri) + " reason=" + safeReason
        runCatching { PipelineLog.record(context, event) }
    }

    private fun formatSuccess(uri: Uri, diagnostics: SetAnalysisDiagnostics): String {
        val decoderType = when (diagnostics.decoderHardwareAccelerated) {
            true -> "hardware"
            false -> if (diagnostics.decoderName == "raw-pcm") "not-applicable" else "software"
            null -> "unknown"
        }
        return listOf(
            "analysis=success",
            "uriScheme=" + (diagnostics.uriScheme ?: "unknown"),
            "uriHash=" + uriHash(uri),
            "mime=" + diagnostics.mimeType,
            "channels=" + diagnostics.channelCount,
            "sampleRateHz=" + diagnostics.sampleRateHz,
            "durationMs=" + diagnostics.durationMs,
            "fileSizeBytes=" + (diagnostics.sourceSizeBytes ?: "unknown"),
            "decoder=" + (diagnostics.decoderName ?: "unknown"),
            "decoderType=" + decoderType,
            "wallTimeMs=" + diagnostics.wallTimeMs,
            "processCpuTimeMs=" + diagnostics.processCpuTimeMs,
            "realtimeFactor=" + decimal(diagnostics.realtimeFactor),
            "extractorReadMs=" + diagnostics.extractorReadMs,
            "inputWaitMs=" + diagnostics.inputWaitMs,
            "outputWaitMs=" + diagnostics.outputWaitMs,
            "accumulationMs=" + diagnostics.accumulationMs,
            "timeouts=" + diagnostics.timeoutCount,
            "lufsMinus10=" + decimal(diagnostics.integratedLufsMinus10),
            "lufsMinus15=" + decimal(diagnostics.integratedLufsMinus15),
            "lufsWithoutRelativeGate=" + decimal(diagnostics.integratedLufsWithoutRelativeGate),
            "relativeGateDiscardedBlocks=" + diagnostics.relativeGateDiscardedBlocks,
            "relativeGateTotalBlocks=" + diagnostics.relativeGateTotalBlocks,
            "relativeGateDiscardedPercent=" + decimal(diagnostics.relativeGateDiscardedBlockRatio * 100f),
            "maxPeakDbfs=" + decimal(diagnostics.maxPeakDbfs),
            "trimDb=" + decimal(diagnostics.calculatedTrimDb),
            "activeLimit=" + (diagnostics.activeGainLimit ?: "unknown")
        ).joinToString(" ")
    }

    private fun decimal(value: Float?): String =
        value?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f", it) } ?: "unknown"

    private fun uriHash(uri: Uri): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(uri.toString().toByteArray(StandardCharsets.UTF_8))
        val hex = "0123456789abcdef"
        return bytes.take(HASH_BYTES).joinToString("") { byte ->
            val value = byte.toInt() and 0xFF
            hex[value ushr 4].toString() + hex[value and 0x0F]
        }
    }

    private const val HASH_BYTES = 8
    private const val MAX_REASON_LENGTH = 256
}

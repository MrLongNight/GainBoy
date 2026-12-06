package io.github.mrlongnight.gainboy.worker

import android.content.Context
import android.net.Uri
import io.github.mrlongnight.gainboy.data.DspPreferencesRepository
import io.github.mrlongnight.gainboy.data.PipelineLog
import io.github.mrlongnight.gainboy.dsp.SetAnalysisGainDiagnostics
import io.github.mrlongnight.gainboy.dsp.SetAnalysisResult
import io.github.mrlongnight.gainboy.dsp.SetAnalysisTelemetrySnapshot
import io.github.mrlongnight.gainboy.dsp.model.DspSettings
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
        } catch (failure: Exception) {
            log(context, "analysis=settings_read_failed " + PipelineLog.formatFailure(failure))
            null
        } finally {
            repository.close()
        }
    }

    fun batchEvent(context: Context, event: String, details: String = "") {
        log(context, "analysis=batch_" + event.safeField() +
            if (details.isBlank()) "" else " " + details.safeField())
    }

    fun batchFailure(context: Context, phase: String, workId: String, failure: Throwable) {
        batchEvent(
            context,
            "failure",
            "phase=" + phase.safeField() +
                " workId=" + workId.safeField() +
                " " + PipelineLog.formatFailure(failure)
        )
    }

    fun analysisStarted(
        context: Context,
        uri: Uri,
        source: String,
        itemIndex: Int? = null,
        itemCount: Int? = null,
        durationMs: Long? = null
    ) {
        log(
            context,
            "analysis=started source=" + source.safeField() +
                " uriScheme=" + (uri.scheme ?: "unknown") +
                " uriHash=" + uriHash(uri) +
                " itemIndex=" + (itemIndex ?: "unknown") +
                " itemCount=" + (itemCount ?: "unknown") +
                " durationMs=" + (durationMs ?: "unknown")
        )
    }

    /** Logs a five-second point-in-time snapshot, including the operation currently in flight. */
    fun analysisTelemetry(
        context: Context,
        uri: Uri,
        source: String,
        event: String,
        snapshot: SetAnalysisTelemetrySnapshot
    ) {
        val eventName = when (event) {
            "decoder_ready" -> "decoder_ready"
            "heartbeat" -> "heartbeat"
            "cancelled" -> "cancelled_snapshot"
            "failed" -> "failure_snapshot"
            else -> "telemetry"
        }
        val decoderType = when (snapshot.decoderHardwareAccelerated) {
            true -> "hardware"
            false -> if (snapshot.decoderName == "raw-pcm") "not-applicable" else "software"
            null -> "unknown"
        }
        val progress = snapshot.progress
        val cpuPercent = if (progress.elapsedMs > 0L) {
            snapshot.processCpuTimeMs.toFloat() / progress.elapsedMs.toFloat() * 100f
        } else {
            0f
        }
        val fields = listOf(
            "phase=" + snapshot.phase,
            "trackPercent=" + progress.percent,
            "mediaPositionMs=" + progress.mediaPositionMs,
            "durationMs=" + progress.durationMs,
            "elapsedMs=" + progress.elapsedMs,
            "lastProgressAgeMs=" + progress.lastProgressAgeMs,
            "observedRealtimeFactor=" + decimal(snapshot.observedRealtimeFactor),
            "mime=" + snapshot.mimeType,
            "channels=" + snapshot.channelCount,
            "sampleRateHz=" + snapshot.sampleRateHz,
            "pcmEncoding=" + (snapshot.pcmEncoding ?: "unknown"),
            "fileSizeBytes=" + (snapshot.sourceSizeBytes ?: "unknown"),
            "decoder=" + (snapshot.decoderName ?: "unknown"),
            "decoderType=" + decoderType,
            "processCpuTimeMs=" + snapshot.processCpuTimeMs,
            "processCpuPercent=" + decimal(cpuPercent),
            "activeOperation=" + snapshot.activeOperation,
            "activeOperationElapsedMs=" + snapshot.activeOperationElapsedMs,
            "extractorReadMs=" + snapshot.extractorReadMs,
            "inputWaitMs=" + snapshot.inputWaitMs,
            "outputWaitMs=" + snapshot.outputWaitMs,
            "accumulationMs=" + snapshot.accumulationMs,
            "pcmProfiledFrames=" + snapshot.pcmProfiledFrames,
            "pcmFilterSampledUs=" + snapshot.pcmFilterSampledNanos / 1_000L,
            "pcmEnergySampledUs=" + snapshot.pcmEnergySampledNanos / 1_000L,
            "timeouts=" + snapshot.timeoutCount,
            "samplesAnalyzed=" + snapshot.samplesAnalyzed
        ).joinToString(" ")
        log(
            context,
            "analysis=" + eventName +
                " source=" + source.safeField() +
                " uriScheme=" + (uri.scheme ?: "unknown") +
                " uriHash=" + uriHash(uri) +
                " " + fields
        )
    }

    fun analysisNotStarted(context: Context, reason: String, failure: Throwable? = null) {
        log(
            context,
            "analysis=not_started reason=" + reason.safeField() +
                failure?.let { " " + PipelineLog.formatFailure(it) }.orEmpty()
        )
    }

    fun analysisSkipped(context: Context, uri: Uri, source: String, reason: String) {
        log(
            context,
            "analysis=skipped source=" + source.safeField() +
                " uriScheme=" + (uri.scheme ?: "unknown") +
                " uriHash=" + uriHash(uri) +
                " reason=" + reason.safeField()
        )
    }

    fun analysisCancelled(context: Context, uri: Uri, source: String) {
        log(
            context,
            "analysis=cancelled source=" + source.safeField() +
                " uriScheme=" + (uri.scheme ?: "unknown") +
                " uriHash=" + uriHash(uri)
        )
    }

    fun cacheFailure(
        context: Context,
        uri: Uri?,
        source: String,
        phase: String,
        failure: Throwable
    ) {
        log(
            context,
            "analysis=cache_failure source=" + source.safeField() +
                " phase=" + phase.safeField() +
                " uriScheme=" + (uri?.scheme ?: "unknown") +
                " uriHash=" + (uri?.let(::uriHash) ?: "unknown") +
                " " + PipelineLog.formatFailure(failure)
        )
    }

    fun cachePersisted(context: Context, uri: Uri, source: String, kind: String) {
        log(context, "analysis=cache_persisted source=" + source.safeField() +
            " kind=" + kind.safeField() + " uriScheme=" + (uri.scheme ?: "unknown") +
            " uriHash=" + uriHash(uri))
    }

    fun analysisSucceeded(
        context: Context,
        uri: Uri,
        result: SetAnalysisResult,
        settings: DspSettings?,
        source: String = "unknown"
    ) {
        val diagnostics = result.diagnostics
        val enriched = diagnostics?.let {
            settings?.let { currentSettings -> SetAnalysisGainDiagnostics.attach(it, currentSettings) } ?: it
        }
        val fields = if (enriched != null) {
            formatDiagnostics(uri, enriched)
        } else {
            listOf(
                "uriScheme=" + (uri.scheme ?: "unknown"),
                "uriHash=" + uriHash(uri),
                "loudnessApplicable=" + result.loudnessApplicable,
                "integratedLufs=" + decimal(result.integratedLufs),
                "maxPeakDbfs=" + decimal(result.maxPeakDbfs),
                "durationMs=" + result.durationMs,
                "samplesAnalyzed=" + result.samplesAnalyzed,
                "diagnostics=unavailable"
            ).joinToString(" ")
        }
        log(context, "analysis=success source=" + source.safeField() + " " + fields)
    }

    fun analysisFailed(
        context: Context,
        uri: Uri,
        reason: String,
        failure: Throwable? = null,
        source: String = "unknown"
    ) {
        val event = "analysis=failure source=" + source.safeField() +
            " uriScheme=" + (uri.scheme ?: "unknown") +
            " uriHash=" + uriHash(uri) +
            " reason=" + reason.replace('\n', ' ').replace('\r', ' ').take(MAX_REASON_LENGTH)
        log(context, event + failure?.let { " " + PipelineLog.formatFailure(it) }.orEmpty())
    }

    private fun formatDiagnostics(
        uri: Uri,
        diagnostics: io.github.mrlongnight.gainboy.dsp.SetAnalysisDiagnostics
    ): String {
        val decoderType = when (diagnostics.decoderHardwareAccelerated) {
            true -> "hardware"
            false -> if (diagnostics.decoderName == "raw-pcm") "not-applicable" else "software"
            null -> "unknown"
        }
        return listOf(
            "uriScheme=" + (uri.scheme ?: "unknown"),
            "uriHash=" + uriHash(uri),
            "mime=" + diagnostics.mimeType,
            "channels=" + diagnostics.channelCount,
            "sampleRateHz=" + diagnostics.sampleRateHz,
            "pcmEncoding=" + (diagnostics.pcmEncoding ?: "unknown"),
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
            "pcmProfiledFrames=" + diagnostics.pcmProfiledFrames,
            "pcmFilterSampledUs=" + diagnostics.pcmFilterSampledNanos / 1_000L,
            "pcmEnergySampledUs=" + diagnostics.pcmEnergySampledNanos / 1_000L,
            "timeouts=" + diagnostics.timeoutCount,
            "lufsMinus10=" + decimal(diagnostics.integratedLufsMinus10),
            "lufsMinus15=" + decimal(diagnostics.integratedLufsMinus15),
            "lufsWithoutRelativeGate=" + decimal(diagnostics.integratedLufsWithoutRelativeGate),
            "relativeGateDiscardedBlocks=" + diagnostics.relativeGateDiscardedBlocks,
            "relativeGateTotalBlocks=" + diagnostics.relativeGateTotalBlocks,
            "relativeGateDiscardedPercent=" + decimal(diagnostics.relativeGateDiscardedBlockRatio * 100f),
            "maxPeakDbfs=" + decimal(diagnostics.maxPeakDbfs),
            "trimDb=" + decimal(diagnostics.calculatedTrimDb),
            "activeLimit=" + (diagnostics.activeGainLimit ?: "unknown"),
            "diagnostics=available"
        ).joinToString(" ")
    }

    private fun log(context: Context, event: String) {
        runCatching { PipelineLog.record(context, event) }
    }

    private fun uriHash(uri: Uri): String = PipelineLog.uriHash(uri.toString())

    private fun String.safeField(): String =
        replace('\n', ' ').replace('\r', ' ').take(MAX_EVENT_FIELD_LENGTH)

    private fun decimal(value: Float?): String =
        value?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f", it) } ?: "unknown"

    private const val MAX_REASON_LENGTH = 256
    private const val MAX_EVENT_FIELD_LENGTH = 6_000
}

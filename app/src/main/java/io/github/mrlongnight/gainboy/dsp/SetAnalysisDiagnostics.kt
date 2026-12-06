package io.github.mrlongnight.gainboy.dsp

import android.content.Context
import android.media.MediaCodecInfo
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.OpenableColumns
import java.io.File

/**
 * Runtime-only measurements collected during one full-set decode.
 *
 * The details are deliberately not part of the Room cache schema. The persisted analysis
 * remains the stable loudness/peak result; detailed timing and decoder diagnostics live
 * only for the current analysis run and are written to PipelineLog by the worker.
 */
data class SetAnalysisDiagnostics(
    val uriScheme: String?,
    val mimeType: String,
    val channelCount: Int,
    val sampleRateHz: Int,
    val durationMs: Long,
    val sourceSizeBytes: Long?,
    val decoderName: String?,
    val decoderHardwareAccelerated: Boolean?,
    val wallTimeMs: Long,
    val processCpuTimeMs: Long,
    val realtimeFactor: Float,
    val extractorReadMs: Long,
    val inputWaitMs: Long,
    val outputWaitMs: Long,
    val accumulationMs: Long,
    val pcmProfiledFrames: Long = 0L,
    val pcmFilterSampledNanos: Long = 0L,
    val pcmEnergySampledNanos: Long = 0L,
    val timeoutCount: Long,
    val integratedLufsMinus10: Float?,
    val integratedLufsMinus15: Float?,
    val integratedLufsWithoutRelativeGate: Float?,
    val relativeGateDiscardedBlocks: Long,
    val relativeGateTotalBlocks: Long,
    val relativeGateDiscardedBlockRatio: Float,
    val maxPeakDbfs: Float,
    val pcmEncoding: Int? = null,
    val calculatedTrimDb: Float? = null,
    val activeGainLimit: String? = null,
    val failureReason: String? = null
)

/** Point-in-time diagnostic state emitted while a decode is still running. */
data class SetAnalysisTelemetrySnapshot(
    val phase: String,
    val progress: SetAnalysisProgressSnapshot,
    val mimeType: String,
    val channelCount: Int,
    val sampleRateHz: Int,
    val pcmEncoding: Int?,
    val sourceSizeBytes: Long?,
    val decoderName: String?,
    val decoderHardwareAccelerated: Boolean?,
    val processCpuTimeMs: Long,
    val extractorReadMs: Long,
    val inputWaitMs: Long,
    val outputWaitMs: Long,
    val accumulationMs: Long,
    val pcmProfiledFrames: Long = 0L,
    val pcmFilterSampledNanos: Long = 0L,
    val pcmEnergySampledNanos: Long = 0L,
    val timeoutCount: Long,
    val activeOperation: String,
    val activeOperationElapsedMs: Long,
    val samplesAnalyzed: Long,
    val observedRealtimeFactor: Float
)

/**
 * Per-analysis instrumentation. Timers wrap one decoder buffer operation at a time,
 * never individual PCM samples. It is called only from the background analyzer.
 */
internal class SetAnalyzerDiagnosticsCollector(
    private val context: Context,
    private val uri: Uri
) {
    private val startedWallNanos = SystemClock.elapsedRealtimeNanos()
    private val startedProcessCpuMs = Process.getElapsedCpuTime()
    private val sourceSizeBytes = querySourceSize()

    @Volatile private var phase = "initializing"
    @Volatile private var mimeType = "unknown"
    @Volatile private var channelCount = 0
    @Volatile private var sampleRateHz = 0
    @Volatile private var pcmEncoding = 0
    @Volatile private var durationMs = 0L
    @Volatile private var decoderName: String? = null
    @Volatile private var decoderHardwareAccelerated: Boolean? = null
    @Volatile private var extractorReadNanos = 0L
    @Volatile private var inputWaitNanos = 0L
    @Volatile private var outputWaitNanos = 0L
    @Volatile private var accumulationNanos = 0L
    @Volatile private var pcmProfiledFrames = 0L
    @Volatile private var pcmFilterSampledNanos = 0L
    @Volatile private var pcmEnergySampledNanos = 0L
    @Volatile private var timeoutCount = 0L
    @Volatile private var samplesAnalyzed = 0L
    @Volatile private var activeOperation = "none"
    @Volatile private var activeOperationStartedNanos = 0L

    fun setPhase(value: String) {
        phase = value
    }

    fun setAudioFormat(mime: String, channels: Int, sampleRate: Int, durationUs: Long) {
        mimeType = mime
        channelCount = channels
        sampleRateHz = sampleRate
        durationMs = durationUs / 1_000L
    }

    fun setPcmEncoding(value: Int) {
        pcmEncoding = value
    }

    fun setRawPcmDecoder() {
        decoderName = "raw-pcm"
        decoderHardwareAccelerated = false
    }

    fun setDecoder(info: MediaCodecInfo) {
        decoderName = info.name
        decoderHardwareAccelerated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            null
        }
    }

    fun recordTimeout() {
        timeoutCount++
    }

    fun recordSamplesAnalyzed(count: Long) {
        samplesAnalyzed = count
    }

    fun recordPcmProfile(snapshot: PcmAccumulationProfileSnapshot) {
        pcmProfiledFrames = snapshot.sampledFrames
        pcmFilterSampledNanos = snapshot.filterNanos
        pcmEnergySampledNanos = snapshot.energyNanos
    }

    fun <T> measureExtractorRead(operation: () -> T): T {
        val started = beginTimedOperation("extractor_read")
        return try {
            operation()
        } finally {
            extractorReadNanos += finishTimedOperation(started)
        }
    }

    fun <T> measureInputWait(operation: () -> T): T {
        val started = beginTimedOperation("decoder_input_wait")
        return try {
            operation()
        } finally {
            inputWaitNanos += finishTimedOperation(started)
        }
    }

    fun <T> measureOutputWait(operation: () -> T): T {
        val started = beginTimedOperation("decoder_output_wait")
        return try {
            operation()
        } finally {
            outputWaitNanos += finishTimedOperation(started)
        }
    }

    fun <T> measureAccumulation(operation: () -> T): T {
        val started = beginTimedOperation("pcm_accumulation")
        return try {
            operation()
        } finally {
            accumulationNanos += finishTimedOperation(started)
        }
    }

    fun snapshot(progress: SetAnalysisProgressSnapshot): SetAnalysisTelemetrySnapshot {
        val elapsedMs = (elapsedSince(startedWallNanos) / NANOS_PER_MILLI).coerceAtLeast(1L)
        val operation = activeOperation
        val operationStart = activeOperationStartedNanos
        val operationElapsedMs = if (operation == "none" || operationStart <= 0L) {
            0L
        } else {
            (elapsedSince(operationStart) / NANOS_PER_MILLI).coerceAtLeast(0L)
        }
        return SetAnalysisTelemetrySnapshot(
            phase = phase,
            progress = progress,
            mimeType = mimeType,
            channelCount = channelCount,
            sampleRateHz = sampleRateHz,
            pcmEncoding = pcmEncoding,
            sourceSizeBytes = sourceSizeBytes,
            decoderName = decoderName,
            decoderHardwareAccelerated = decoderHardwareAccelerated,
            processCpuTimeMs = (Process.getElapsedCpuTime() - startedProcessCpuMs).coerceAtLeast(0L),
            extractorReadMs = extractorReadNanos / NANOS_PER_MILLI,
            inputWaitMs = inputWaitNanos / NANOS_PER_MILLI,
            outputWaitMs = outputWaitNanos / NANOS_PER_MILLI,
            accumulationMs = accumulationNanos / NANOS_PER_MILLI,
            pcmProfiledFrames = pcmProfiledFrames,
            pcmFilterSampledNanos = pcmFilterSampledNanos,
            pcmEnergySampledNanos = pcmEnergySampledNanos,
            timeoutCount = timeoutCount,
            activeOperation = operation,
            activeOperationElapsedMs = operationElapsedMs,
            samplesAnalyzed = samplesAnalyzed,
            observedRealtimeFactor = progress.mediaPositionMs.toFloat() / elapsedMs.toFloat()
        )
    }

    fun build(analysis: LoudnessAccumulator.Result): SetAnalysisDiagnostics {
        val wallTimeMs = (elapsedSince(startedWallNanos) / NANOS_PER_MILLI).coerceAtLeast(1L)
        val processCpuTimeMs = (Process.getElapsedCpuTime() - startedProcessCpuMs).coerceAtLeast(0L)
        return SetAnalysisDiagnostics(
            uriScheme = uri.scheme,
            mimeType = mimeType,
            channelCount = channelCount,
            sampleRateHz = sampleRateHz,
            durationMs = durationMs,
            sourceSizeBytes = sourceSizeBytes,
            decoderName = decoderName,
            decoderHardwareAccelerated = decoderHardwareAccelerated,
            wallTimeMs = wallTimeMs,
            processCpuTimeMs = processCpuTimeMs,
            realtimeFactor = durationMs.toFloat() / wallTimeMs.toFloat(),
            extractorReadMs = extractorReadNanos / NANOS_PER_MILLI,
            inputWaitMs = inputWaitNanos / NANOS_PER_MILLI,
            outputWaitMs = outputWaitNanos / NANOS_PER_MILLI,
            accumulationMs = accumulationNanos / NANOS_PER_MILLI,
            pcmProfiledFrames = pcmProfiledFrames,
            pcmFilterSampledNanos = pcmFilterSampledNanos,
            pcmEnergySampledNanos = pcmEnergySampledNanos,
            timeoutCount = timeoutCount,
            integratedLufsMinus10 = analysis.integratedLufs,
            integratedLufsMinus15 = analysis.integratedLufsMinus15,
            integratedLufsWithoutRelativeGate = analysis.integratedLufsWithoutRelativeGate,
            relativeGateDiscardedBlocks = analysis.relativeGateDiscardedBlocks,
            relativeGateTotalBlocks = analysis.relativeGateTotalBlocks,
            relativeGateDiscardedBlockRatio = analysis.relativeGateDiscardedBlockRatio,
            maxPeakDbfs = analysis.maxPeakDbfs,
            pcmEncoding = pcmEncoding
        )
    }

    private fun beginTimedOperation(name: String): Long {
        val started = SystemClock.elapsedRealtimeNanos()
        activeOperationStartedNanos = started
        activeOperation = name
        return started
    }

    private fun finishTimedOperation(started: Long): Long {
        val elapsed = elapsedSince(started)
        activeOperation = "none"
        activeOperationStartedNanos = 0L
        return elapsed
    }

    private fun querySourceSize(): Long? {
        val contentSize = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst() && column >= 0 && !cursor.isNull(column)) {
                    cursor.getLong(column).takeIf { it >= 0L }
                } else {
                    null
                }
            }
        }.getOrNull()
        if (contentSize != null) return contentSize
        if (uri.scheme != "file") return null
        val path = uri.path ?: return null
        return runCatching { File(path).takeIf { it.isFile }?.length() }.getOrNull()
    }

    private fun elapsedSince(startedNanos: Long): Long =
        (SystemClock.elapsedRealtimeNanos() - startedNanos).coerceAtLeast(0L)

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

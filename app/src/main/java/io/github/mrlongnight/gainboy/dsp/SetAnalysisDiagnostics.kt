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
    val timeoutCount: Long,
    val integratedLufsMinus10: Float?,
    val integratedLufsMinus15: Float?,
    val integratedLufsWithoutRelativeGate: Float?,
    val relativeGateDiscardedBlocks: Long,
    val relativeGateTotalBlocks: Long,
    val relativeGateDiscardedBlockRatio: Float,
    val maxPeakDbfs: Float,
    val calculatedTrimDb: Float? = null,
    val activeGainLimit: String? = null,
    val failureReason: String? = null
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

    private var mimeType = "unknown"
    private var channelCount = 0
    private var sampleRateHz = 0
    private var durationMs = 0L
    private var decoderName: String? = null
    private var decoderHardwareAccelerated: Boolean? = null
    private var extractorReadNanos = 0L
    private var inputWaitNanos = 0L
    private var outputWaitNanos = 0L
    private var accumulationNanos = 0L
    private var timeoutCount = 0L

    fun setAudioFormat(mime: String, channels: Int, sampleRate: Int, durationUs: Long) {
        mimeType = mime
        channelCount = channels
        sampleRateHz = sampleRate
        durationMs = durationUs / 1_000L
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

    fun <T> measureExtractorRead(operation: () -> T): T {
        val started = SystemClock.elapsedRealtimeNanos()
        return try {
            operation()
        } finally {
            extractorReadNanos += elapsedSince(started)
        }
    }

    fun <T> measureInputWait(operation: () -> T): T {
        val started = SystemClock.elapsedRealtimeNanos()
        return try {
            operation()
        } finally {
            inputWaitNanos += elapsedSince(started)
        }
    }

    fun <T> measureOutputWait(operation: () -> T): T {
        val started = SystemClock.elapsedRealtimeNanos()
        return try {
            operation()
        } finally {
            outputWaitNanos += elapsedSince(started)
        }
    }

    fun <T> measureAccumulation(operation: () -> T): T {
        val started = SystemClock.elapsedRealtimeNanos()
        return try {
            operation()
        } finally {
            accumulationNanos += elapsedSince(started)
        }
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
            timeoutCount = timeoutCount,
            integratedLufsMinus10 = analysis.integratedLufs,
            integratedLufsMinus15 = analysis.integratedLufsMinus15,
            integratedLufsWithoutRelativeGate = analysis.integratedLufsWithoutRelativeGate,
            relativeGateDiscardedBlocks = analysis.relativeGateDiscardedBlocks,
            relativeGateTotalBlocks = analysis.relativeGateTotalBlocks,
            relativeGateDiscardedBlockRatio = analysis.relativeGateDiscardedBlockRatio,
            maxPeakDbfs = analysis.maxPeakDbfs
        )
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

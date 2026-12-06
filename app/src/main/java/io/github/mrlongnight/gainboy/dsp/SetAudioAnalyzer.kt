package io.github.mrlongnight.gainboy.dsp

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UnsupportedAudioFormatException(message: String) : IllegalArgumentException(message)

/** Orchestrates a complete-set decode without retaining decoded PCM. */
class SetAudioAnalyzer {
    suspend fun analyze(
        context: Context,
        uri: Uri,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
        onTelemetry: (event: String, snapshot: SetAnalysisTelemetrySnapshot) -> Unit = { _, _ -> }
    ): SetAnalysisResult = withContext(Dispatchers.Default) {
        val diagnostics = SetAnalyzerDiagnosticsCollector(context, uri)
        val extractor = MediaExtractor()
        val progress = SetAnalysisProgress(0L, onProgress = onProgress)
        var codec: MediaCodec? = null

        coroutineScope {
            fun publishTelemetry(event: String) {
                runCatching {
                    onTelemetry(event, diagnostics.snapshot(progress.snapshot()))
                }
            }

            val heartbeat = launch(Dispatchers.IO) {
                while (isActive) {
                    delay(TELEMETRY_INTERVAL_MS)
                    publishTelemetry("heartbeat")
                }
            }

            try {
                diagnostics.setPhase("extractor_open")
                diagnostics.measureExtractorRead { extractor.setDataSource(context, uri, null) }
                diagnostics.setPhase("track_metadata")
                val trackIndex = findAudioTrack(extractor)
                extractor.selectTrack(trackIndex)
                val inputFormat = extractor.getTrackFormat(trackIndex)
                val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                    ?: throw UnsupportedAudioFormatException("Audio-MIME fehlt")
                val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
                } else {
                    0L
                }
                if (durationUs <= 0L) {
                    throw UnsupportedAudioFormatException("Audiodauer nicht verfügbar")
                }

                val sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                diagnostics.setAudioFormat(mime, channelCount, sampleRate, durationUs)
                progress.setDurationUs(durationUs)
                val pcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                    inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else {
                    AudioFormat.ENCODING_PCM_16BIT
                }
                diagnostics.setPcmEncoding(pcmEncoding)
                val pcmConfig = intArrayOf(pcmEncoding, channelCount, sampleRate)
                val accumulator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    LoudnessAccumulator.withFusedMultiplyAdd(sampleRate, channelCount)
                } else {
                    LoudnessAccumulator(sampleRate, channelCount)
                }
                val isRawPcm = mime.equals("audio/raw", ignoreCase = true)

                diagnostics.setPhase(if (isRawPcm) "raw_pcm_setup" else "decoder_setup")
                if (isRawPcm) {
                    diagnostics.setRawPcmDecoder()
                } else {
                    val decoder = MediaCodec.createDecoderByType(mime)
                    codec = decoder
                    diagnostics.setDecoder(decoder.codecInfo)
                    decoder.configure(inputFormat, null, null, 0)
                    decoder.start()
                }

                diagnostics.setPhase(if (isRawPcm) "raw_pcm_decode" else "decoder_decode")
                publishTelemetry("decoder_ready")
                if (isRawPcm) {
                    val rawBuffer = ByteBuffer.allocate(rawBufferCapacity(inputFormat))
                        .order(ByteOrder.LITTLE_ENDIAN)
                    SetAnalyzerDecodeLoop.decodeRawStream(
                        extractor, rawBuffer, pcmConfig[0], accumulator, progress, diagnostics
                    )
                } else {
                    SetAnalyzerDecodeLoop.decodeCodecStream(
                        extractor, codec!!, pcmConfig, accumulator, progress, diagnostics
                    )
                }

                diagnostics.setPhase("result_calculation")
                progress.complete()
                val analysis = accumulator.result()
                SetAnalysisResult(
                    integratedLufs = analysis.integratedLufs,
                    maxPeakDbfs = analysis.maxPeakDbfs,
                    durationMs = durationUs / 1_000L,
                    samplesAnalyzed = analysis.samplesAnalyzed,
                    loudnessApplicable = analysis.applicable && analysis.integratedLufs != null,
                    diagnostics = diagnostics.build(analysis)
                )
            } catch (cancelled: CancellationException) {
                diagnostics.setPhase("cancelled")
                publishTelemetry("cancelled")
                throw cancelled
            } catch (failure: Exception) {
                diagnostics.setPhase("failed")
                publishTelemetry("failed")
                throw failure
            } finally {
                heartbeat.cancel()
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }
    }

    private fun rawBufferCapacity(format: MediaFormat): Int {
        val requested = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
        } else {
            DEFAULT_RAW_BUFFER_BYTES
        }
        return requested.coerceIn(MIN_RAW_BUFFER_BYTES, MAX_RAW_BUFFER_BYTES)
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        var index = 0
        while (index < extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true) return index
            index++
        }
        throw UnsupportedAudioFormatException("Die Datei enthält keine unterstützte Audiospur")
    }

    private companion object {
        const val DEFAULT_RAW_BUFFER_BYTES = 512 * 1024
        const val MIN_RAW_BUFFER_BYTES = 64 * 1024
        const val MAX_RAW_BUFFER_BYTES = 4 * 1024 * 1024
        const val TELEMETRY_INTERVAL_MS = 5_000L
    }
}

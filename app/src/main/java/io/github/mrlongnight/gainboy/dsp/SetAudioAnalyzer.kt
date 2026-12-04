package io.github.mrlongnight.gainboy.dsp

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class UnsupportedAudioFormatException(message: String) : IllegalArgumentException(message)

/** Decodes the complete set sequentially without retaining decoded PCM. */
class SetAudioAnalyzer {
    suspend fun analyze(
        context: Context,
        uri: Uri,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): SetAnalysisResult = withContext(Dispatchers.Default) {
        val diagnostics = SetAnalyzerDiagnosticsCollector(context, uri)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            diagnostics.measureExtractorRead { extractor.setDataSource(context, uri, null) }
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
            val pcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }
            val pcmConfig = intArrayOf(pcmEncoding, channelCount, sampleRate)
            val accumulator = LoudnessAccumulator(sampleRate, channelCount)
            val progress = SetAnalysisProgress(durationUs, onProgress)
            val isRawPcm = mime.equals("audio/raw", ignoreCase = true)

            if (isRawPcm) {
                val rawBuffer = ByteBuffer.allocate(rawBufferCapacity(inputFormat))
                    .order(ByteOrder.LITTLE_ENDIAN)
                diagnostics.setRawPcmDecoder()
                decodeRawStream(extractor, rawBuffer, pcmConfig[0], accumulator, progress, diagnostics)
            } else {
                val decoder = MediaCodec.createDecoderByType(mime)
                codec = decoder
                diagnostics.setDecoder(decoder.codecInfo)
                decoder.configure(inputFormat, null, null, 0)
                decoder.start()
                decodeStream(extractor, decoder, pcmConfig, accumulator, progress, diagnostics)
            }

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
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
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

    private suspend fun decodeRawStream(
        extractor: MediaExtractor,
        buffer: ByteBuffer,
        encoding: Int,
        accumulator: LoudnessAccumulator,
        progress: SetAnalysisProgress,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ) {
        while (true) {
            currentCoroutineContext().ensureActive()
            val sampleTime = extractor.sampleTime
            if (sampleTime < 0L) break
            buffer.clear()
            val size = diagnostics.measureExtractorRead { extractor.readSampleData(buffer, 0) }
            if (size <= 0) break
            buffer.position(0)
            buffer.limit(size)
            diagnostics.measureAccumulation { SetAnalyzerPcmAccumulator.accumulate(buffer, encoding, accumulator) }
            progress.update(sampleTime)
            diagnostics.measureExtractorRead { extractor.advance() }
        }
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

    private suspend fun decodeStream(
        extractor: MediaExtractor,
        codec: MediaCodec,
        pcmConfig: IntArray,
        accumulator: LoudnessAccumulator,
        progress: SetAnalysisProgress,
        diagnostics: SetAnalyzerDiagnosticsCollector
    ) {
        val info = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false
        var idlePolls = 0
        while (!outputEnded) {
            currentCoroutineContext().ensureActive()
            var madeProgress = false
            if (!inputEnded) {
                val inputIndex = diagnostics.measureInputWait { codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US) }
                if (inputIndex < 0) diagnostics.recordTimeout()
                if (inputIndex >= 0) {
                    val input = codec.getInputBuffer(inputIndex)
                        ?: throw UnsupportedAudioFormatException("Decoder-Inputbuffer nicht verfügbar")
                    input.clear()
                    val sampleTime = extractor.sampleTime
                    val size = if (sampleTime >= 0L) diagnostics.measureExtractorRead { extractor.readSampleData(input, 0) } else -1
                    if (size < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, size, sampleTime, 0)
                        progress.update(sampleTime)
                        diagnostics.measureExtractorRead { extractor.advance() }
                    }
                    madeProgress = true
                }
            }

            val outputIndex = diagnostics.measureOutputWait { codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US) }
            if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) diagnostics.recordTimeout()
            when {
                outputIndex >= 0 -> {
                    val output = codec.getOutputBuffer(outputIndex)
                    val codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (output != null && info.size > 0 && !codecConfig) {
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        diagnostics.measureAccumulation {
                            SetAnalyzerPcmAccumulator.accumulate(output, pcmConfig[0], accumulator)
                        }
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(outputIndex, false)
                    madeProgress = true
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val format = codec.outputFormat
                    if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmConfig[0] = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        val outputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (outputChannels != pcmConfig[1]) {
                            throw UnsupportedAudioFormatException("Decoder hat die Kanalzahl geändert")
                        }
                    }
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        val outputSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (outputSampleRate != pcmConfig[2]) {
                            throw UnsupportedAudioFormatException("Decoder hat die Samplerate geändert")
                        }
                    }
                    madeProgress = true
                }
            }
            idlePolls = if (madeProgress) 0 else idlePolls + 1
            if (idlePolls > MAX_IDLE_POLLS) {
                throw UnsupportedAudioFormatException("Audio-Decoder liefert keine Daten mehr")
            }
        }
    }

    private companion object {
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val MAX_IDLE_POLLS = 5_000
        const val DEFAULT_RAW_BUFFER_BYTES = 512 * 1024
        const val MIN_RAW_BUFFER_BYTES = 64 * 1024
        const val MAX_RAW_BUFFER_BYTES = 4 * 1024 * 1024
    }
}

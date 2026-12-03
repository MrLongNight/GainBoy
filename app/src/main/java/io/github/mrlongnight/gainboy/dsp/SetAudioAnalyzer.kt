package io.github.mrlongnight.gainboy.dsp

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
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
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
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
            val pcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }
            val pcmConfig = intArrayOf(pcmEncoding, channelCount, sampleRate)
            val accumulator = LoudnessAccumulator(sampleRate, channelCount)
            val progress = AnalysisProgress(durationUs, onProgress)
            val isRawPcm = mime.equals("audio/raw", ignoreCase = true)

            if (isRawPcm) {
                val rawBuffer = ByteBuffer.allocate(rawBufferCapacity(inputFormat))
                    .order(ByteOrder.LITTLE_ENDIAN)
                decodeRawStream(extractor, rawBuffer, pcmConfig[0], accumulator, progress)
            } else {
                val decoder = MediaCodec.createDecoderByType(mime)
                codec = decoder
                decoder.configure(inputFormat, null, null, 0)
                decoder.start()
                decodeStream(extractor, decoder, pcmConfig, accumulator, progress)
            }

            progress.complete()
            val analysis = accumulator.result()
            if (!analysis.applicable) {
                throw UnsupportedAudioFormatException(
                    "Lautheitsanalyse für mehr als zwei Kanäle nicht anwendbar"
                )
            }
            val integratedLufs = analysis.integratedLufs
                ?: throw UnsupportedAudioFormatException("Keine vollständigen 400-ms-Lautheitsblöcke decodiert")
            val headroomDb = -analysis.maxPeakDbfs
            val loudnessTrimDb = -14f - integratedLufs
            val peakSafeTrimDb = headroomDb - PEAK_SAFETY_MARGIN_DB
            val recommendedTrimDb = min(loudnessTrimDb, peakSafeTrimDb).coerceIn(-12f, 12f)
            SetAnalysisResult(
                estimatedLufs = integratedLufs,
                rmsDbfs = integratedLufs + RMS_TO_LUFS_OFFSET,
                peakDbfs = analysis.maxPeakDbfs,
                headroomDb = headroomDb,
                recommendedTrimDb = recommendedTrimDb,
                samplesAnalyzed = analysis.samplesAnalyzed,
                windowsAnalyzed = 1,
                sampledSeconds = durationUs / 1_000_000f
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
        progress: AnalysisProgress
    ) {
        while (true) {
            currentCoroutineContext().ensureActive()
            val sampleTime = extractor.sampleTime
            if (sampleTime < 0L) break
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size <= 0) break
            buffer.position(0)
            buffer.limit(size)
            accumulatePcm(buffer, encoding, accumulator)
            progress.update(sampleTime)
            extractor.advance()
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
        progress: AnalysisProgress
    ) {
        val info = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false
        var idlePolls = 0
        while (!outputEnded) {
            currentCoroutineContext().ensureActive()
            var madeProgress = false
            if (!inputEnded) {
                val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val input = codec.getInputBuffer(inputIndex)
                        ?: throw UnsupportedAudioFormatException("Decoder-Inputbuffer nicht verfügbar")
                    input.clear()
                    val sampleTime = extractor.sampleTime
                    val size = if (sampleTime >= 0L) extractor.readSampleData(input, 0) else -1
                    if (size < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, size, sampleTime, 0)
                        progress.update(sampleTime)
                        extractor.advance()
                    }
                    madeProgress = true
                }
            }

            val outputIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
            when {
                outputIndex >= 0 -> {
                    val output = codec.getOutputBuffer(outputIndex)
                    val codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (output != null && info.size > 0 && !codecConfig) {
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        accumulatePcm(output, pcmConfig[0], accumulator)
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

    private fun accumulatePcm(buffer: ByteBuffer, encoding: Int, accumulator: LoudnessAccumulator) {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> while (buffer.remaining() >= 4) accumulator.add(buffer.float)
            AudioFormat.ENCODING_PCM_16BIT -> while (buffer.remaining() >= 2) accumulator.add(buffer.short / 32768f)
            AudioFormat.ENCODING_PCM_8BIT -> while (buffer.remaining() >= 1) {
                accumulator.add(((buffer.get().toInt() and 0xFF) - 128) / 128f)
            }
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> while (buffer.remaining() >= 3) {
                val value = (buffer.get().toInt() and 0xFF) or
                    ((buffer.get().toInt() and 0xFF) shl 8) or
                    ((buffer.get().toInt() and 0xFF) shl 16)
                val signed = if (value and 0x800000 != 0) value or -0x1000000 else value
                accumulator.add(signed / 8_388_608f)
            }
            AudioFormat.ENCODING_PCM_32BIT -> while (buffer.remaining() >= 4) {
                accumulator.add(buffer.int / 2_147_483_648f)
            }
            else -> throw UnsupportedAudioFormatException("PCM-Encoding $encoding wird nicht unterstützt")
        }
    }

    private class AnalysisProgress(
        private val durationUs: Long,
        private val onProgress: (Int, Int) -> Unit
    ) {
        private var lastReportedTimeUs = -1L

        fun update(sampleTimeUs: Long) {
            if (sampleTimeUs < 0L) return
            if (lastReportedTimeUs < 0L || sampleTimeUs - lastReportedTimeUs >= PROGRESS_INTERVAL_US) {
                lastReportedTimeUs = sampleTimeUs
                publish(sampleTimeUs)
            }
        }

        fun complete() {
            publish(durationUs)
        }

        private fun publish(sampleTimeUs: Long) {
            val fraction = sampleTimeUs.coerceIn(0L, durationUs).toDouble() / durationUs
            onProgress((fraction * 100.0).toInt().coerceIn(0, 100), 100)
        }
    }

    private companion object {
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val MAX_IDLE_POLLS = 5_000
        const val DEFAULT_RAW_BUFFER_BYTES = 512 * 1024
        const val MIN_RAW_BUFFER_BYTES = 64 * 1024
        const val MAX_RAW_BUFFER_BYTES = 4 * 1024 * 1024
        const val PROGRESS_INTERVAL_US = 1_000_000L
        const val PEAK_SAFETY_MARGIN_DB = 1f
        const val RMS_TO_LUFS_OFFSET = 0.691f
    }
}

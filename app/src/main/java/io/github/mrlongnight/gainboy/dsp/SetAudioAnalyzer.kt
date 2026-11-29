package io.github.mrlongnight.gainboy.dsp

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class UnsupportedAudioFormatException(message: String) : IllegalArgumentException(message)

/** Decodes five short, distributed windows rather than scanning an entire long DJ set. */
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
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else 0L
            val windows = sampleWindows(durationUs)
            val pcmConfig = intArrayOf(AudioFormat.ENCODING_PCM_16BIT, inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
            val accumulator = SetAnalysisAccumulator()
            var sampledUs = 0L

            windows.forEachIndexed { index, window ->
                currentCoroutineContext().ensureActive()
                if (index > 0) codec.flush()
                extractor.seekTo(window.first, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                decodeWindow(extractor, codec, window.first, window.second, pcmConfig, accumulator)
                sampledUs += (window.second - window.first).coerceAtLeast(0L)
                onProgress(index + 1, windows.size)
            }
            accumulator.result(windows.size, sampledUs / 1_000_000f)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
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

    private fun sampleWindows(durationUs: Long): List<Pair<Long, Long>> {
        if (durationUs <= 0L) {
            throw UnsupportedAudioFormatException("Audiodauer nicht verfügbar; repräsentativer Stichproben-Scan nicht möglich")
        }
        return SetAnalysisWindows.create(durationUs)
    }

    private suspend fun decodeWindow(
        extractor: MediaExtractor,
        codec: MediaCodec,
        startUs: Long,
        endUs: Long,
        pcmConfig: IntArray,
        accumulator: SetAnalysisAccumulator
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
                    val size = if (sampleTime >= 0L && sampleTime <= endUs) extractor.readSampleData(input, 0) else -1
                    if (size < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, size, sampleTime, 0)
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
                    if (output != null && info.size > 0 && !codecConfig &&
                        info.presentationTimeUs >= startUs && info.presentationTimeUs <= endUs
                    ) {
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
                        pcmConfig[1] = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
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

    private fun accumulatePcm(buffer: java.nio.ByteBuffer, encoding: Int, accumulator: SetAnalysisAccumulator) {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> while (buffer.remaining() >= 4) accumulator.add(buffer.float)
            AudioFormat.ENCODING_PCM_16BIT -> while (buffer.remaining() >= 2) accumulator.add(buffer.short / 32768f)
            else -> throw UnsupportedAudioFormatException("PCM-Encoding $encoding wird nicht unterstützt")
        }
    }

    private companion object {
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val MAX_IDLE_POLLS = 5_000
    }
}
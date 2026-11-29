package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Builds a real, seek-aligned overview waveform from short PCM windows distributed across a track.
 * It deliberately samples the timeline instead of decoding a multi-hour set linearly.
 */
class AudioWaveformRepository {
    suspend fun load(
        context: Context,
        uri: Uri,
        requestedBars: Int = 144,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<Float> = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val trackIndex = findAudioTrack(extractor)
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IOException("Audio-MIME fehlt")
            val durationUs = format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            if (durationUs <= 0L) throw IOException("Audiodauer für Waveform nicht verfügbar")
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val windows = AudioWaveformWindowPlanner.create(durationUs, requestedBars)
            val pcmEncoding = intArrayOf(AudioFormat.ENCODING_PCM_16BIT)
            val peaks = FloatArray(windows.size)
            var maximum = 0f
            windows.forEachIndexed { index, window ->
                currentCoroutineContext().ensureActive()
                if (index > 0) decoder.flush()
                extractor.seekTo(window.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                peaks[index] = decodeWindow(extractor, decoder, window.startUs, window.endUs, pcmEncoding)
                maximum = maxOf(maximum, peaks[index])
                onProgress(index + 1, windows.size)
            }

            val safeMaximum = maximum.coerceAtLeast(0.0001f)
            peaks.map { (it / safeMaximum).coerceIn(0.025f, 1f) }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (index in 0 until extractor.trackCount) {
            if (extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                return index
            }
        }
        throw IOException("Die Datei enthält keine Audiospur")
    }

    private suspend fun decodeWindow(
        extractor: MediaExtractor,
        codec: MediaCodec,
        startUs: Long,
        endUs: Long,
        pcmEncoding: IntArray
    ): Float {
        val info = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false
        var peak = 0f
        var idlePolls = 0
        while (!outputEnded) {
            currentCoroutineContext().ensureActive()
            var madeProgress = false
            if (!inputEnded) {
                val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val input = codec.getInputBuffer(inputIndex) ?: throw IOException("Decoder-Inputbuffer fehlt")
                    input.clear()
                    val timeUs = extractor.sampleTime
                    val size = if (timeUs >= 0L && timeUs <= endUs) extractor.readSampleData(input, 0) else -1
                    if (size < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, size, timeUs, 0)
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
                        info.presentationTimeUs in startUs..endUs
                    ) {
                        output.position(info.offset)
                        output.limit(info.offset + info.size)
                        peak = maxOf(peak, readPeak(output.slice().order(ByteOrder.LITTLE_ENDIAN), pcmEncoding[0]))
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(outputIndex, false)
                    madeProgress = true
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outputFormat = codec.outputFormat
                    if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding[0] = outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    madeProgress = true
                }
            }
            idlePolls = if (madeProgress) 0 else idlePolls + 1
            if (idlePolls > MAX_IDLE_POLLS) throw IOException("Audio-Decoder reagiert nicht mehr")
        }
        return peak
    }

    private fun readPeak(buffer: java.nio.ByteBuffer, encoding: Int): Float {
        var peak = 0f
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> while (buffer.remaining() >= 4) {
                val sample = buffer.float
                if (sample.isFinite()) peak = maxOf(peak, kotlin.math.abs(sample))
            }
            AudioFormat.ENCODING_PCM_16BIT -> while (buffer.remaining() >= 2) {
                peak = maxOf(peak, kotlin.math.abs(buffer.short / 32768f))
            }
            else -> throw IOException("PCM-Encoding $encoding wird nicht unterstützt")
        }
        return peak
    }

    private companion object {
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val MAX_IDLE_POLLS = 5_000
    }
}

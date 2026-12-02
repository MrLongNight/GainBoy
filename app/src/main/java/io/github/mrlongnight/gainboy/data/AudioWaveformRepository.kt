package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Builds seek-aligned waveform peaks from short PCM windows. Full-track overviews are cached;
 * moving detail windows are decoded on demand without scanning a multi-hour set linearly.
 */
class AudioWaveformRepository {
    suspend fun load(
        context: Context,
        uri: Uri,
        requestedBars: Int = 144,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        windowStartUs: Long? = null,
        windowEndUs: Long? = null
    ): List<Float> = withContext(Dispatchers.IO) {
        val isFullTrack = windowStartUs == null && windowEndUs == null
        val cache = if (isFullTrack) try {
            AudioAnalysisCacheRepository(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } else null
        val fingerprint = if (isFullTrack) MediaStoreAudioFingerprintReader.read(context, uri) else null
        val cached = try {
            if (windowStartUs == null && windowEndUs == null) {
                cache?.waveform(uri, fingerprint, requestedBars)
            } else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (cached != null) return@withContext cached

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val trackIndex = findAudioTrack(extractor)
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IOException("Audio-MIME fehlt")
            // MediaFormat.getLong throws NullPointerException for a missing key, so check it first.
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else 0L
            if (durationUs <= 0L) throw IOException("Audiodauer für Waveform nicht verfügbar")
            val isRawPcm = mime.equals("audio/raw", ignoreCase = true)
            val decoder = if (isRawPcm) null else MediaCodec.createDecoderByType(mime)
            codec = decoder
            if (decoder != null) {
                decoder.configure(format, null, null, 0)
                decoder.start()
            }

            val windows = AudioWaveformWindowPlanner.create(
                durationUs = durationUs,
                requestedBars = requestedBars,
                windowStartUs = windowStartUs ?: 0L,
                windowEndUs = windowEndUs ?: durationUs
            )
            val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else AudioFormat.ENCODING_PCM_16BIT
            val pcmEncoding = intArrayOf(encoding)
            // Raw PCM (WAV) samples are little-endian; ByteBuffer defaults to big-endian.
            val rawBuffer = if (isRawPcm) {
                ByteBuffer.allocate(rawBufferCapacity(format)).order(ByteOrder.LITTLE_ENDIAN)
            } else null
            val peaks = FloatArray(windows.size)
            var maximum = 0f
            windows.forEachIndexed { index, window ->
                currentCoroutineContext().ensureActive()
                extractor.seekTo(window.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                peaks[index] = if (isRawPcm) {
                    decodeRawWindow(extractor, window.startUs, window.endUs, rawBuffer!!, encoding)
                } else {
                    val activeDecoder = decoder ?: throw IOException("Audio-Decoder fehlt")
                    if (index > 0) activeDecoder.flush()
                    decodeWindow(extractor, activeDecoder, window.startUs, window.endUs, pcmEncoding)
                }
                maximum = maxOf(maximum, peaks[index])
                onProgress(index + 1, windows.size)
            }

            val safeMaximum = maximum.coerceAtLeast(0.0001f)
            val normalized = peaks.map { (it / safeMaximum).coerceIn(0.025f, 1f) }
            if (windowStartUs == null && windowEndUs == null && fingerprint != null && cache != null) {
                try {
                    cache.saveWaveform(uri, fingerprint, requestedBars, normalized)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A cache write must not make a playable track's waveform unavailable.
                }
            }
            normalized
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun rawBufferCapacity(format: MediaFormat): Int {
        val requested = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
        } else DEFAULT_RAW_BUFFER_BYTES
        return requested.coerceIn(MIN_RAW_BUFFER_BYTES, MAX_RAW_BUFFER_BYTES)
    }

    private suspend fun decodeRawWindow(
        extractor: MediaExtractor,
        startUs: Long,
        endUs: Long,
        buffer: ByteBuffer,
        encoding: Int
    ): Float {
        var peak = 0f
        while (true) {
            currentCoroutineContext().ensureActive()
            val sampleTime = extractor.sampleTime
            if (sampleTime < 0L || sampleTime > endUs) break
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size <= 0) break
            if (sampleTime >= startUs) {
                buffer.position(0)
                buffer.limit(size)
                peak = maxOf(peak, readPeak(buffer, encoding))
            }
            extractor.advance()
        }
        return peak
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
            AudioFormat.ENCODING_PCM_8BIT -> while (buffer.remaining() >= 1) {
                peak = maxOf(peak, kotlin.math.abs(((buffer.get().toInt() and 0xFF) - 128) / 128f))
            }
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> while (buffer.remaining() >= 3) {
                val value = (buffer.get().toInt() and 0xFF) or
                    ((buffer.get().toInt() and 0xFF) shl 8) or
                    ((buffer.get().toInt() and 0xFF) shl 16)
                val signed = if (value and 0x800000 != 0) value or -0x1000000 else value
                peak = maxOf(peak, kotlin.math.abs(signed / 8_388_608f))
            }
            AudioFormat.ENCODING_PCM_32BIT -> while (buffer.remaining() >= 4) {
                peak = maxOf(peak, kotlin.math.abs(buffer.int / 2_147_483_648f))
            }
            else -> throw IOException("PCM-Encoding $encoding wird nicht unterstützt")
        }
        return peak
    }

    private companion object {
        const val DEQUEUE_TIMEOUT_US = 10_000L
        const val MAX_IDLE_POLLS = 5_000
        const val DEFAULT_RAW_BUFFER_BYTES = 512 * 1024
        const val MIN_RAW_BUFFER_BYTES = 64 * 1024
        const val MAX_RAW_BUFFER_BYTES = 4 * 1024 * 1024
    }
}

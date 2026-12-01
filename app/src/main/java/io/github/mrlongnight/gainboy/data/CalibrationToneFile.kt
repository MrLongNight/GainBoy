package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.min

/** Creates a reference WAV with three 1 kHz levels for checking playback headroom by ear. */
object CalibrationToneFile {
    fun create(context: Context): Uri {
        val sampleRate = 48_000
        val toneFrames = sampleRate * 2
        val silenceFrames = sampleRate / 2
        val frameCount = toneFrames * 3 + silenceFrames * 2
        val dataBytes = frameCount * CHANNELS * BYTES_PER_SAMPLE
        val file = File(context.cacheDir, "gainboy-calibration.wav")

        BufferedOutputStream(FileOutputStream(file, false)).use { output ->
            output.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeIntLe(output, dataBytes + 36)
            output.write("WAVE".toByteArray(Charsets.US_ASCII))
            output.write("fmt ".toByteArray(Charsets.US_ASCII))
            writeIntLe(output, 16)
            writeShortLe(output, 1)
            writeShortLe(output, CHANNELS)
            writeIntLe(output, sampleRate)
            writeIntLe(output, sampleRate * CHANNELS * BYTES_PER_SAMPLE)
            writeShortLe(output, CHANNELS * BYTES_PER_SAMPLE)
            writeShortLe(output, BYTES_PER_SAMPLE * 8)
            output.write("data".toByteArray(Charsets.US_ASCII))
            writeIntLe(output, dataBytes)

            val levelsDb = floatArrayOf(-24f, -18f, -12f)
            for (segment in levelsDb.indices) {
                val amplitude = Math.pow(10.0, levelsDb[segment] / 20.0)
                var frame = 0
                while (frame < toneFrames) {
                    val phase = 2.0 * PI * TONE_HZ * frame / sampleRate
                    val sample = (sin(phase) * amplitude * Short.MAX_VALUE).toInt()
                    writeShortLe(output, sample)
                    writeShortLe(output, sample)
                    frame++
                }
                if (segment < levelsDb.lastIndex) {
                    var silence = 0
                    while (silence < silenceFrames) {
                        writeShortLe(output, 0)
                        writeShortLe(output, 0)
                        silence++
                    }
                }
            }
        }
        return Uri.fromFile(file)
    }

    private fun writeShortLe(output: BufferedOutputStream, value: Int) {
        output.write(value and 0xFF)
        output.write((value shr 8) and 0xFF)
    }

    private fun writeIntLe(output: BufferedOutputStream, value: Int) {
        output.write(value and 0xFF)
        output.write((value shr 8) and 0xFF)
        output.write((value shr 16) and 0xFF)
        output.write((value shr 24) and 0xFF)
    }

    private const val CHANNELS = 2
    private const val BYTES_PER_SAMPLE = 2
    private const val TONE_HZ = 1_000
}

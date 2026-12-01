package io.github.mrlongnight.gainboy.data

import android.content.Context
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Creates nine 2-second reference tones: three levels crossed with three frequencies. */
object CalibrationToneFile {
    fun create(context: Context): Uri {
        val sampleRate = CalibrationTonePlan.SAMPLE_RATE
        val toneFrames = (sampleRate * CalibrationTonePlan.TONE_DURATION_MILLIS / 1000L).toInt()
        val silenceFrames = (sampleRate * CalibrationTonePlan.SILENCE_DURATION_MILLIS / 1000L).toInt()
        val frameCount = toneFrames * CalibrationTonePlan.tones.size +
            silenceFrames * (CalibrationTonePlan.tones.size - 1)
        val dataBytes = frameCount * CHANNELS * BYTES_PER_SAMPLE
        val file = File(context.cacheDir, FILE_NAME)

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

            CalibrationTonePlan.tones.forEachIndexed { index, tone ->
                val amplitude = 10.0.pow(tone.levelDbfs / 20.0)
                var frame = 0
                while (frame < toneFrames) {
                    val phase = 2.0 * PI * tone.frequencyHz * frame / sampleRate
                    val sample = (sin(phase) * amplitude * Short.MAX_VALUE).toInt()
                    writeShortLe(output, sample)
                    writeShortLe(output, sample)
                    frame++
                }
                if (index < CalibrationTonePlan.tones.lastIndex) {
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

    const val FILE_NAME = "gainboy-calibration.wav"
    private const val CHANNELS = 2
    private const val BYTES_PER_SAMPLE = 2
}

package io.github.mrlongnight.gainboy.dsp

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Converts one decoder output buffer; callers time this whole operation, not individual samples. */
internal object SetAnalyzerPcmAccumulator {
    fun accumulate(buffer: ByteBuffer, encoding: Int, accumulator: LoudnessAccumulator) {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT ->
                while (buffer.remaining() >= 4) accumulator.add(buffer.float)
            AudioFormat.ENCODING_PCM_16BIT ->
                while (buffer.remaining() >= 2) accumulator.add(buffer.short / 32768f)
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
            AudioFormat.ENCODING_PCM_32BIT ->
                while (buffer.remaining() >= 4) accumulator.add(buffer.int / 2_147_483_648f)
            else -> throw UnsupportedAudioFormatException("PCM-Encoding $encoding wird nicht unterstützt")
        }
    }
}

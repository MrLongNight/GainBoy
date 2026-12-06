package io.github.mrlongnight.gainboy.dsp

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Android encoding adapter with one reusable conversion buffer per decode stream. */
internal class SetAnalyzerPcmAccumulator {
    private var samples = FloatArray(0)

    fun accumulate(buffer: ByteBuffer, encoding: Int, accumulator: LoudnessAccumulator) {
        val sampleEncoding = when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> PcmSampleEncoding.FLOAT32
            AudioFormat.ENCODING_PCM_16BIT -> PcmSampleEncoding.PCM_16_BIT
            AudioFormat.ENCODING_PCM_8BIT -> PcmSampleEncoding.PCM_8_BIT
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> PcmSampleEncoding.PCM_24_BIT_PACKED
            AudioFormat.ENCODING_PCM_32BIT -> PcmSampleEncoding.PCM_32_BIT
            else -> throw UnsupportedAudioFormatException("PCM-Encoding $encoding wird nicht unterstützt")
        }
        if (sampleEncoding == PcmSampleEncoding.PCM_16_BIT) {
            accumulator.addInterleavedPcm16(buffer)
            return
        }
        val requiredSamples = PcmSampleConverter.sampleCount(buffer, sampleEncoding)
        if (samples.size < requiredSamples) samples = FloatArray(requiredSamples)
        val convertedSamples = PcmSampleConverter.convert(buffer, sampleEncoding, samples)
        accumulator.addInterleaved(samples, convertedSamples)
    }
}

/** Android-independent PCM sample formats for JVM-testable conversion. */
internal enum class PcmSampleEncoding(val bytesPerSample: Int) {
    FLOAT32(4),
    PCM_16_BIT(2),
    PCM_8_BIT(1),
    PCM_24_BIT_PACKED(3),
    PCM_32_BIT(4)
}

/** Converts little-endian PCM bytes into a caller-owned reusable float buffer. */
internal object PcmSampleConverter {
    fun sampleCount(buffer: ByteBuffer, encoding: PcmSampleEncoding): Int =
        buffer.remaining() / encoding.bytesPerSample

    fun convert(
        buffer: ByteBuffer,
        encoding: PcmSampleEncoding,
        destination: FloatArray
    ): Int {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        val count = sampleCount(buffer, encoding)
        require(destination.size >= count) { "Destination buffer is smaller than the PCM block" }
        var index = 0
        when (encoding) {
            PcmSampleEncoding.FLOAT32 -> while (index < count) {
                destination[index++] = buffer.float
            }
            PcmSampleEncoding.PCM_16_BIT -> while (index < count) {
                destination[index++] = buffer.short / 32768f
            }
            PcmSampleEncoding.PCM_8_BIT -> while (index < count) {
                destination[index++] = ((buffer.get().toInt() and 0xFF) - 128) / 128f
            }
            PcmSampleEncoding.PCM_24_BIT_PACKED -> while (index < count) {
                val value = (buffer.get().toInt() and 0xFF) or
                    ((buffer.get().toInt() and 0xFF) shl 8) or
                    ((buffer.get().toInt() and 0xFF) shl 16)
                val signed = if (value and 0x800000 != 0) value or -0x1000000 else value
                destination[index++] = signed / 8_388_608f
            }
            PcmSampleEncoding.PCM_32_BIT -> while (index < count) {
                destination[index++] = buffer.int / 2_147_483_648f
            }
        }
        return count
    }
}

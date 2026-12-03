package io.github.mrlongnight.gainboy.dsp

import java.nio.ByteBuffer

internal object PcmCodec {
    fun decodePcm16(buffer: ByteBuffer, output: FloatArray, frameCount: Int) {
        var index = 0
        while (index < frameCount) {
            output[index] = buffer.short / 32768f
            index++
        }
    }

    fun decodePcm16Stereo(
        buffer: ByteBuffer,
        left: FloatArray,
        right: FloatArray,
        frameCount: Int
    ) {
        var index = 0
        while (index < frameCount) {
            left[index] = buffer.short / 32768f
            right[index] = buffer.short / 32768f
            index++
        }
    }

    fun encodePcm16(input: FloatArray, buffer: ByteBuffer, frameCount: Int) {
        var index = 0
        while (index < frameCount) {
            buffer.putShort(toPcm16(input[index]))
            index++
        }
    }

    fun encodePcm16Stereo(
        left: FloatArray,
        right: FloatArray,
        buffer: ByteBuffer,
        frameCount: Int
    ) {
        var index = 0
        while (index < frameCount) {
            buffer.putShort(toPcm16(left[index]))
            buffer.putShort(toPcm16(right[index]))
            index++
        }
    }

    fun decodeFloat(buffer: ByteBuffer, output: FloatArray, frameCount: Int) {
        var index = 0
        while (index < frameCount) {
            output[index] = finite(buffer.float)
            index++
        }
    }

    fun decodeFloatStereo(
        buffer: ByteBuffer,
        left: FloatArray,
        right: FloatArray,
        frameCount: Int
    ) {
        var index = 0
        while (index < frameCount) {
            left[index] = finite(buffer.float)
            right[index] = finite(buffer.float)
            index++
        }
    }

    fun encodeFloat(input: FloatArray, buffer: ByteBuffer, frameCount: Int) {
        var index = 0
        while (index < frameCount) {
            buffer.putFloat(finite(input[index]))
            index++
        }
    }

    fun encodeFloatStereo(
        left: FloatArray,
        right: FloatArray,
        buffer: ByteBuffer,
        frameCount: Int
    ) {
        var index = 0
        while (index < frameCount) {
            buffer.putFloat(finite(left[index]))
            buffer.putFloat(finite(right[index]))
            index++
        }
    }

    /**
     * Rounds to nearest instead of truncating to remove constant DC/rounding bias.
     * Exact for decoded PCM16 input.
     */
    private fun toPcm16(value: Float): Short =
        Math.round(finite(value).coerceIn(-1f, 1f) * 32768f)
            .coerceIn(-32768, 32767)
            .toShort()

    private fun finite(value: Float): Float =
        if (value.isFinite()) value else 0f
}

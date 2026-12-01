package io.github.mrlongnight.gainboy.data

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Compact little-endian float encoding for normalized waveform peaks stored as a Room BLOB. */
internal object WaveformPeakCodec {
    fun encode(peaks: List<Float>): ByteArray {
        val bytes = ByteArray(peaks.size * Float.SIZE_BYTES)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var index = 0
        while (index < peaks.size) {
            val value = peaks[index]
            buffer.putFloat(if (value.isFinite()) value.coerceIn(0f, 1f) else 0f)
            index++
        }
        return bytes
    }

    fun decode(encoded: ByteArray, expectedBarCount: Int): List<Float>? {
        if (expectedBarCount < 0 || encoded.size != expectedBarCount * Float.SIZE_BYTES) return null
        val buffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN)
        val result = ArrayList<Float>(expectedBarCount)
        while (buffer.remaining() >= Float.SIZE_BYTES) {
            val peak = buffer.float
            if (!peak.isFinite()) return null
            result.add(peak.coerceIn(0f, 1f))
        }
        return result
    }
}

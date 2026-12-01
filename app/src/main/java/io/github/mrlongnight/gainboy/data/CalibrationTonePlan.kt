package io.github.mrlongnight.gainboy.data

/** One entry in the developer-only 3-level × 3-frequency calibration sequence. */
internal data class CalibrationToneSpec(val levelDbfs: Float, val frequencyHz: Int)

/** Pure timing and signal plan shared by WAV generation, gain sampling and JVM tests. */
internal object CalibrationTonePlan {
    const val SAMPLE_RATE = 48_000
    const val TONE_DURATION_MILLIS = 2_000L
    const val SILENCE_DURATION_MILLIS = 250L
    const val SEGMENT_INTERVAL_MILLIS = TONE_DURATION_MILLIS + SILENCE_DURATION_MILLIS
    private val levelsDbfs = floatArrayOf(-24f, -18f, -12f)
    private val frequenciesHz = intArrayOf(100, 1_000, 10_000)

    val tones: List<CalibrationToneSpec> = buildList {
        for (level in levelsDbfs) for (frequency in frequenciesHz) {
            add(CalibrationToneSpec(level, frequency))
        }
    }

    val totalDurationMillis: Long =
        tones.size * TONE_DURATION_MILLIS + (tones.size - 1) * SILENCE_DURATION_MILLIS

    /** Returns -1 for silence or for a position outside the nine reference tones. */
    fun toneIndexAtPosition(positionMillis: Long): Int {
        if (positionMillis < 0L || positionMillis >= totalDurationMillis) return -1
        val index = (positionMillis / SEGMENT_INTERVAL_MILLIS).toInt()
        return if (index in tones.indices && positionMillis % SEGMENT_INTERVAL_MILLIS < TONE_DURATION_MILLIS) index else -1
    }
}

package io.github.mrlongnight.gainboy.dsp.model

/** Shared gain limits for analysis recommendations and the playback gain chain. */
object GainPolicy {
    const val PRE_GAIN_DB = -6f
    const val MIN_TOTAL_GAIN_DB = -12f
    const val MAX_TOTAL_GAIN_DB = 18f

    /** Static trim is relative to the fixed pre-gain, so their sum stays inside the total range. */
    const val MIN_TRIM_DB = MIN_TOTAL_GAIN_DB - PRE_GAIN_DB
    const val MAX_TRIM_DB = MAX_TOTAL_GAIN_DB - PRE_GAIN_DB

    fun clampTotalGainDb(value: Float): Float =
        (if (value.isFinite()) value else 0f).coerceIn(MIN_TOTAL_GAIN_DB, MAX_TOTAL_GAIN_DB)

    fun clampTrimDb(value: Float, preGainDb: Float = PRE_GAIN_DB): Float {
        val safePreGainDb = if (preGainDb.isFinite()) preGainDb else PRE_GAIN_DB
        return (if (value.isFinite()) value else 0f)
            .coerceIn(MIN_TOTAL_GAIN_DB - safePreGainDb, MAX_TOTAL_GAIN_DB - safePreGainDb)
    }
}

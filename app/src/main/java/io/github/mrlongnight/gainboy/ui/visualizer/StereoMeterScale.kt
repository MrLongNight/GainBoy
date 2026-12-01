package io.github.mrlongnight.gainboy.ui.visualizer

import kotlin.math.log10

internal enum class MeterZone {
    SAFE,
    WARNING,
    CLIPPING
}

/** Pure mapping from linear RMS to the three safety zones of the player meter. */
internal object StereoMeterScale {
    const val SEGMENT_COUNT = 24
    const val FLOOR_DBFS = -54f
    const val GREEN_SEGMENT_END = 18
    const val YELLOW_SEGMENT_END = 22

    fun segmentsForRms(rms: Float): Int {
        if (!rms.isFinite() || rms <= 0f) return 0
        val dbfs = 20f * log10(rms)
        if (dbfs <= FLOOR_DBFS) return 0
        if (dbfs >= 0f) return SEGMENT_COUNT
        return (((dbfs - FLOOR_DBFS) / -FLOOR_DBFS) * SEGMENT_COUNT)
            .toInt()
            .coerceIn(0, SEGMENT_COUNT)
    }

    fun zoneForSegment(index: Int): MeterZone = when {
        index < GREEN_SEGMENT_END -> MeterZone.SAFE
        index < YELLOW_SEGMENT_END -> MeterZone.WARNING
        else -> MeterZone.CLIPPING
    }
}

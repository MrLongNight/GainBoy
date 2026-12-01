package io.github.mrlongnight.gainboy.ui.visualizer

import kotlin.math.log10

internal enum class MeterZone {
    SAFE,
    WARNING,
    CLIPPING
}

/** Pure mapping between linear RMS/peak amplitude, dBFS and the three meter safety zones. */
internal object StereoMeterScale {
    const val SEGMENT_COUNT = 24
    const val FLOOR_DBFS = -54f
    const val GREEN_SEGMENT_END = 18
    const val YELLOW_SEGMENT_END = 22

    fun decibelsForAmplitude(amplitude: Float): Float {
        if (!amplitude.isFinite() || amplitude <= 0f) return FLOOR_DBFS - 66f
        return 20f * log10(amplitude)
    }

    fun segmentsForRms(rms: Float): Int {
        val dbfs = decibelsForAmplitude(rms)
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

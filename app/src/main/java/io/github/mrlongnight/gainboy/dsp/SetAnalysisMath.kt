package io.github.mrlongnight.gainboy.dsp

import kotlin.math.log10

/** Shared BS.1770 loudness conversion used by the streaming accumulator. */
internal object SetAnalysisMath {
    fun loudnessFromMeanSquare(meanSquare: Double): Double {
        if (!meanSquare.isFinite() || meanSquare <= 0.0) return Double.NEGATIVE_INFINITY
        return -0.691 + 10.0 * log10(meanSquare)
    }
}

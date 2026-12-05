package io.github.mrlongnight.gainboy.ui.visualizer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/** Draws the pre-gain input RMS as a thin marker over the post-DSP output meter. */
internal fun DrawScope.drawOriginalInputRmsMarker(inputRms: Float, color: Color) {
    val safeInputRms = if (inputRms.isFinite()) inputRms.coerceAtLeast(0f) else 0f
    val inputSegments = StereoMeterScale.segmentsForRms(safeInputRms)
    val markerWidth = 2.dp.toPx()
    val centerX = inputSegments.toFloat() / StereoMeterScale.SEGMENT_COUNT * size.width
    val markerLeft = (centerX - markerWidth / 2f)
        .coerceIn(0f, (size.width - markerWidth).coerceAtLeast(0f))
    drawRect(
        color = color,
        topLeft = Offset(markerLeft, 0f),
        size = Size(markerWidth, size.height)
    )
}

package io.github.mrlongnight.gainboy.ui.visualizer

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import kotlin.math.ln

object VisualizerUtils {
    fun frequencyToX(frequencyHz: Float, width: Float): Float {
        val normalized = ln((frequencyHz.coerceIn(20f, 20_000f) / 20f).toDouble()) / ln(1000.0)
        return (normalized.toFloat() * width).coerceIn(0f, width)
    }

    fun dbToSegments(db: Float, segmentCount: Int): Int {
        if (!db.isFinite()) return 0
        return (((db + 72f).coerceIn(0f, 72f) / 72f) * segmentCount)
            .toInt().coerceIn(0, segmentCount)
    }

    fun dbFromLinear(value: Float): Float {
        if (!value.isFinite() || value <= 1e-6f) return -120f
        return (20.0 * kotlin.math.log10(value.toDouble())).toFloat()
    }

    fun DrawScope.drawSegments(
        x: Float,
        top: Float,
        width: Float,
        height: Float,
        segmentCount: Int,
        filledSegments: Int,
        color: Color,
        gap: Float = 2f
    ) {
        if (segmentCount <= 0) return
        val segmentHeight = height / segmentCount
        val filled = filledSegments.coerceIn(0, segmentCount)
        var index = 0
        while (index < filled) {
            val y = top + height - (index + 1) * segmentHeight + gap * 0.5f
            drawRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size((width - gap).coerceAtLeast(0f), (segmentHeight - gap).coerceAtLeast(0f))
            )
            index++
        }
    }

    fun DrawScope.drawHorizontalSegments(
        x: Float,
        top: Float,
        width: Float,
        height: Float,
        segmentCount: Int,
        filledSegments: Int,
        color: Color,
        gap: Float = 2f
    ) {
        if (segmentCount <= 0) return
        val segmentWidth = width / segmentCount
        val filled = filledSegments.coerceIn(0, segmentCount)
        var index = 0
        while (index < filled) {
            val left = x + index * segmentWidth + gap * 0.5f
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size((segmentWidth - gap).coerceAtLeast(0f), height)
            )
            index++
        }
    }

    fun DrawScope.drawSegmentsFromRight(
        right: Float,
        top: Float,
        width: Float,
        height: Float,
        segmentCount: Int,
        filledSegments: Int,
        color: Color,
        gap: Float = 2f
    ) {
        if (segmentCount <= 0) return
        val segmentWidth = width / segmentCount
        val filled = filledSegments.coerceIn(0, segmentCount)
        var index = 0
        while (index < filled) {
            val x = right - (index + 1) * segmentWidth + gap * 0.5f
            drawRect(
                color = color,
                topLeft = Offset(x, top),
                size = Size((segmentWidth - gap).coerceAtLeast(0f), height)
            )
            index++
        }
    }

    val LevelColor: Color
        @Composable get() = GainBoyColors.Olive
    val ReductionColor: Color
        @Composable get() = GainBoyColors.Amber
    val ClipColor: Color
        @Composable get() = GainBoyColors.Play
}
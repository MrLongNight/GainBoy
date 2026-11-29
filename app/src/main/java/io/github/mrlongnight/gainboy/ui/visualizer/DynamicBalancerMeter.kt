package io.github.mrlongnight.gainboy.ui.visualizer

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import kotlinx.coroutines.isActive
import kotlin.math.abs

@Composable
fun DynamicBalancerMeter(meteringProvider: () -> DspMetering, modifier: Modifier = Modifier) {
    val framePulse = remember { mutableIntStateOf(0) }
    val textPaint = remember {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11f
            typeface = Typeface.create("sans-serif-monospace", Typeface.BOLD)
        }
    }
    LaunchedEffect(Unit) {
        while (isActive) withFrameNanos { framePulse.intValue++ }
    }

    Canvas(modifier.fillMaxWidth().height(116.dp)) {
        @Suppress("UNUSED_VARIABLE") val frame = framePulse.intValue
        val meter = meteringProvider()
        val baseline = size.height * 0.55f
        val columnWidth = size.width / 5f
        val maxHeight = size.height * 0.34f
        drawLine(
            GainBoyColors.Muted,
            androidx.compose.ui.geometry.Offset(0f, baseline),
            androidx.compose.ui.geometry.Offset(size.width, baseline),
            1f
        )
        var index = 0
        while (index < 5) {
            val gain = meter.balancerGainsDb.getOrElse(index) { 0f }.coerceIn(-12f, 12f)
            val height = abs(gain) / 12f * maxHeight
            val x = index * columnWidth + columnWidth * 0.28f
            val color = if (gain >= 0f) GainBoyColors.Olive else GainBoyColors.Amber
            val y = if (gain >= 0f) baseline - height else baseline
            drawRect(
                color,
                androidx.compose.ui.geometry.Offset(x, y),
                androidx.compose.ui.geometry.Size(columnWidth * 0.44f, height.coerceAtLeast(2f))
            )
            val name = BAND_LABELS[index]
            drawContext.canvas.nativeCanvas.drawText(name, x - 2f, size.height - 4f, textPaint)
            if (meter.bandKillFreeze.getOrElse(index) { false }) {
                drawRect(
                    GainBoyColors.Amber,
                    androidx.compose.ui.geometry.Offset(x, 2f),
                    androidx.compose.ui.geometry.Size(columnWidth * 0.44f, 3f)
                )
            }
            index++
        }
        val canvas = drawContext.canvas.nativeCanvas
        if (meter.breakFreeze) {
            drawRect(
                GainBoyColors.Amber,
                androidx.compose.ui.geometry.Offset(4f, 3f),
                androidx.compose.ui.geometry.Size(100f, 19f)
            )
            textPaint.color = android.graphics.Color.BLACK
            canvas.drawText("BREAK FREEZE", 8f, 17f, textPaint)
            textPaint.color = android.graphics.Color.WHITE
        }
        var kill = false
        var i = 0
        while (i < meter.bandKillFreeze.size) {
            if (meter.bandKillFreeze[i]) kill = true
            i++
        }
        if (kill) {
            drawRect(
                GainBoyColors.Play,
                androidx.compose.ui.geometry.Offset(112f, 3f),
                androidx.compose.ui.geometry.Size(82f, 19f)
            )
            textPaint.color = android.graphics.Color.WHITE
            canvas.drawText("KILL HOLD", 117f, 17f, textPaint)
        }
    }
}

private val BAND_LABELS = arrayOf("SUB", "LOW", "L-MID", "H-MID", "HIGH")
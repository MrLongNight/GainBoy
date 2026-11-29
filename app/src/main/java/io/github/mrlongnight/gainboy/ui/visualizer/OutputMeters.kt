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

@Composable
fun OutputMeters(
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val framePulse = remember { mutableIntStateOf(0) }
    val textPaint = remember {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }
    val valueChars = remember { CharArray(10) }
    LaunchedEffect(Unit) {
        while (isActive) withFrameNanos { framePulse.intValue++ }
    }

    Canvas(modifier.fillMaxWidth().height(if (compact) 62.dp else 96.dp)) {
        @Suppress("UNUSED_VARIABLE") val frame = framePulse.intValue
        val meter = meteringProvider()
        val canvas = drawContext.canvas.nativeCanvas
        val leftPeak = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(meter.outputPeakL), 16)
        val rightPeak = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(meter.outputPeakR), 16)
        val leftRms = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(meter.outputRmsL), 16)
        val rightRms = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(meter.outputRmsR), 16)
        val meterColorL = if (leftPeak >= 15) GainBoyColors.Play else GainBoyColors.Olive
        val meterColorR = if (rightPeak >= 15) GainBoyColors.Play else GainBoyColors.Olive
        val barLeft = 18f
        val barWidth = size.width * 0.53f
        val rowHeight = if (compact) 8f else 14f
        val rowGap = if (compact) 4f else 6f
        val firstY = if (compact) 2f else 4f
        val row1 = firstY
        val row2 = firstY + rowHeight + rowGap
        val row3 = firstY + 2f * (rowHeight + rowGap)
        val row4 = firstY + 3f * (rowHeight + rowGap)
        VisualizerUtils.run {
            drawSegments(barLeft, row1, barWidth, rowHeight, 16, leftPeak, meterColorL, 1f)
            drawSegments(barLeft, row2, barWidth, rowHeight, 16, leftRms, GainBoyColors.Amber, 1f)
            drawSegments(barLeft, row3, barWidth, rowHeight, 16, rightPeak, meterColorR, 1f)
            drawSegments(barLeft, row4, barWidth, rowHeight, 16, rightRms, GainBoyColors.Amber, 1f)
        }
        canvas.drawText("L", 3f, row1 + rowHeight, textPaint)
        canvas.drawText("L RMS", 3f, row2 + rowHeight, textPaint)
        canvas.drawText("R", 3f, row3 + rowHeight, textPaint)
        canvas.drawText("R RMS", 3f, row4 + rowHeight, textPaint)

        val textX = barLeft + barWidth + 10f
        val lufsLength = writeNumber(meter.shortTermLufs, valueChars)
        canvas.drawText(valueChars, 0, lufsLength, textX, 15f, textPaint)
        canvas.drawText("LUFS", textX + 52f, 15f, textPaint)
        val agcLength = writeNumber(meter.agcGainDb, valueChars)
        canvas.drawText(valueChars, 0, agcLength, textX, 32f, textPaint)
        canvas.drawText("AGC dB", textX + 52f, 32f, textPaint)

        val gr = meter.limiterGainReductionDb.coerceIn(0f, 12f)
        val grSegments = (gr / 12f * 12f).toInt()
        val grY = if (compact) 51f else 82f
        canvas.drawText("GR", textX, grY + 9f, textPaint)
        VisualizerUtils.run {
            drawSegmentsFromRight(size.width - 3f, grY, size.width * 0.25f, 8f, 12, grSegments, GainBoyColors.Amber, 1f)
        }    }
}

private fun writeNumber(value: Float, target: CharArray): Int {
    val finite = if (value.isFinite()) value else 0f
    val negative = finite < 0f
    val absolute = kotlin.math.abs(finite).coerceAtMost(999f)
    val whole = absolute.toInt()
    var index = 0
    if (negative) target[index++] = '-'
    if (whole >= 100) target[index++] = ('0'.code + whole / 100).toChar()
    if (whole >= 10) target[index++] = ('0'.code + (whole / 10) % 10).toChar()
    target[index++] = ('0'.code + whole % 10).toChar()
    target[index++] = '.'
    target[index++] = ('0'.code + ((absolute * 10f).toInt() % 10)).toChar()
    return index
}
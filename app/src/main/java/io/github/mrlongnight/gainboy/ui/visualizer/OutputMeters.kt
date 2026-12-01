package io.github.mrlongnight.gainboy.ui.visualizer

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive

@Composable
fun OutputMeters(
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val framePulse = remember { mutableIntStateOf(0) }
    val stereoRmsFlow = remember {
        StereoRmsEvents.flow.map { sample -> StereoRmsValues(sample[0], sample[1]) }
    }
    val stereoRms by stereoRmsFlow.collectAsStateWithLifecycle(StereoRmsValues.EMPTY)
    val density = LocalDensity.current.density
    val textPaint = remember(density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 12f * density
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }
    val valueChars = remember { CharArray(10) }
    LaunchedEffect(Unit) {
        while (isActive) withFrameNanos { framePulse.intValue++ }
    }

    Canvas(modifier.fillMaxWidth().height(if (compact) 82.dp else 176.dp)) {
        @Suppress("UNUSED_VARIABLE") val frame = framePulse.intValue
        val meter = meteringProvider()
        val canvas = drawContext.canvas.nativeCanvas
        val segments = if (compact) 16 else 24
        val leftPeak = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(meter.outputPeakL), segments)
        val rightPeak = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(meter.outputPeakR), segments)
        val leftRms = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(stereoRms.left), segments)
        val rightRms = VisualizerUtils.dbToSegments(VisualizerUtils.dbFromLinear(stereoRms.right), segments)
        val meterColorL = if (leftPeak >= segments - 2) GainBoyColors.Play else GainBoyColors.Olive
        val meterColorR = if (rightPeak >= segments - 2) GainBoyColors.Play else GainBoyColors.Olive
        val barLeft = (if (compact) 18f else 38f) * density
        val barWidth = size.width * if (compact) 0.53f else 0.56f
        val rowHeight = (if (compact) 8f else 24f) * density
        val rowGap = (if (compact) 4f else 8f) * density
        val firstY = (if (compact) 2f else 5f) * density
        val row1 = firstY
        val row2 = firstY + rowHeight + rowGap
        val row3 = firstY + 2f * (rowHeight + rowGap)
        val row4 = firstY + 3f * (rowHeight + rowGap)
        VisualizerUtils.run {
            drawHorizontalSegments(barLeft, row1, barWidth, rowHeight, segments, leftPeak, meterColorL, 2f * density)
            drawHorizontalSegments(barLeft, row2, barWidth, rowHeight, segments, leftRms, GainBoyColors.Amber, 2f * density)
            drawHorizontalSegments(barLeft, row3, barWidth, rowHeight, segments, rightPeak, meterColorR, 2f * density)
            drawHorizontalSegments(barLeft, row4, barWidth, rowHeight, segments, rightRms, GainBoyColors.Amber, 2f * density)
        }
        canvas.drawText("L", 3f * density, row1 + rowHeight, textPaint)
        canvas.drawText("L RMS", 3f * density, row2 + rowHeight, textPaint)
        canvas.drawText("R", 3f * density, row3 + rowHeight, textPaint)
        canvas.drawText("R RMS", 3f * density, row4 + rowHeight, textPaint)

        val textX = barLeft + barWidth + 10f * density
        val lufsLength = writeNumber(meter.shortTermLufs, valueChars)
        canvas.drawText(valueChars, 0, lufsLength, textX, 15f * density, textPaint)
        canvas.drawText("LEVEL dB", textX + 52f * density, 15f * density, textPaint)
        val agcLength = writeNumber(meter.agcGainDb, valueChars)
        canvas.drawText(valueChars, 0, agcLength, textX, 32f * density, textPaint)
        canvas.drawText("GAIN dB", textX + 52f * density, 32f * density, textPaint)

        val gr = meter.limiterGainReductionDb.coerceIn(0f, 12f)
        val grSegments = (gr / 12f * 12f).toInt()
        val grY = (if (compact) 66f else 150f) * density
        canvas.drawText("GR", textX, grY + 9f * density, textPaint)
        VisualizerUtils.run {
            drawSegmentsFromRight(size.width - 3f * density, grY, size.width * 0.25f, 8f * density, 12, grSegments, GainBoyColors.Amber, 1f * density)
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
private data class StereoRmsValues(val left: Float, val right: Float) {
    companion object {
        val EMPTY = StereoRmsValues(0f, 0f)
    }
}

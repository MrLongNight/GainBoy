package io.github.mrlongnight.gainboy.ui.visualizer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsFrame
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import java.util.Locale
import kotlinx.coroutines.flow.map

/** Two independent RMS meters with per-window peak numbers and a shared dBFS scale. */
@Composable
fun OutputMeters(
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val meterFlow = remember {
        StereoRmsEvents.flow.map { StereoRmsEvents.readLatest() }
    }
    val stereoMeter by meterFlow.collectAsStateWithLifecycle(StereoRmsFrame.EMPTY)

    Column(
        modifier = modifier.padding(vertical = if (compact) 2.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
    ) {
        StereoMeterRow(
            label = "L",
            rms = stereoMeter.leftRms,
            peak = stereoMeter.leftPeak,
            meteringProvider = meteringProvider,
            isLeft = true,
            compact = compact
        )
        StereoMeterRow(
            label = "R",
            rms = stereoMeter.rightRms,
            peak = stereoMeter.rightPeak,
            meteringProvider = meteringProvider,
            isLeft = false,
            compact = compact
        )
        MeterScaleLabels(compact = compact)
        GainStageBar(meteringProvider)
        OutputMeterTelemetry(meteringProvider)
    }
}


@Composable
internal fun OutputMeterTelemetry(meteringProvider: () -> DspMetering) {
    val palette = currentGainBoyPalette()
    val lufsText = remember { CharArray(12) }
    val trimText = remember { CharArray(12) }
    val limiterText = remember { CharArray(12) }
    val paint = remember(palette.text) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.text.toArgb()
            typeface = Typeface.MONOSPACE
        }
    }
    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
        val meter = meteringProvider()
        val lufsCount = writeMeterValue(meter.shortTermLufs, lufsText, false)
        val trimCount = writeMeterValue(meter.trimGainDb, trimText, true)
        val limiterDb = meter.limiterGainReductionDb.coerceAtLeast(0f)
        val limiterCount = writeMeterValue(limiterDb, limiterText, false)
        val firstX = 0f
        val secondX = size.width / 3f
        val thirdX = size.width * 2f / 3f
        val baseline = 11.dp.toPx()
        paint.textSize = 9.dp.toPx()
        val native = drawContext.canvas.nativeCanvas
        native.drawText("LUFS", firstX, baseline, paint)
        native.drawText(lufsText, 0, lufsCount, firstX + 30.dp.toPx(), baseline, paint)
        native.drawText("TRIM", secondX, baseline, paint)
        native.drawText(trimText, 0, trimCount, secondX + 27.dp.toPx(), baseline, paint)
        native.drawText("GR", thirdX, baseline, paint)
        native.drawText(limiterText, 0, limiterCount, thirdX + 16.dp.toPx(), baseline, paint)
        val barTop = 21.dp.toPx()
        val barHeight = 5.dp.toPx()
        drawRoundRect(
            color = palette.outline,
            topLeft = Offset(0f, barTop),
            size = Size(size.width, barHeight),
            cornerRadius = CornerRadius(barHeight / 2f)
        )
        val grWidth = size.width * (limiterDb / 12f).coerceIn(0f, 1f)
        if (grWidth > 0f) {
            drawRoundRect(
                color = palette.amber,
                topLeft = Offset(size.width - grWidth, barTop),
                size = Size(grWidth, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f)
            )
        }
    }
}

/** Writes a signed one-decimal value into a reusable buffer without allocating in Canvas. */
private fun writeMeterValue(value: Float, target: CharArray, showPlus: Boolean): Int {
    val safe = if (value.isFinite()) value else 0f
    var index = 0
    if (safe < 0f) target[index++] = '-' else if (showPlus) target[index++] = '+'
    val magnitude = kotlin.math.abs(safe).coerceAtMost(999.9f)
    val whole = magnitude.toInt()
    if (whole >= 100) target[index++] = ('0'.code + whole / 100).toChar()
    if (whole >= 10) target[index++] = ('0'.code + (whole / 10) % 10).toChar()
    target[index++] = ('0'.code + whole % 10).toChar()
    target[index++] = '.'
    target[index++] = ('0'.code + (((magnitude - whole) * 10f).toInt().coerceIn(0, 9))).toChar()
    return index
}

@Composable
private fun StereoMeterRow(
    label: String,
    rms: Float,
    peak: Float,
    meteringProvider: () -> DspMetering,
    isLeft: Boolean,
    compact: Boolean
) {
    val palette = currentGainBoyPalette()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                color = palette.text,
                fontFamily = FontFamily.Monospace,
                fontSize = if (compact) 10.sp else 11.sp
            )
            Text(
                formatPeakDbfs(peak),
                color = palette.olive,
                fontFamily = FontFamily.Monospace,
                fontSize = if (compact) 9.sp else 10.sp,
                textAlign = TextAlign.End
            )
        }
        Canvas(
            modifier = Modifier.fillMaxWidth().height(if (compact) 12.dp else 18.dp)
        ) {
            val filled = StereoMeterScale.segmentsForRms(rms)
            val segmentWidth = size.width / StereoMeterScale.SEGMENT_COUNT
            val gap = 2.dp.toPx()
            var index = 0
            while (index < StereoMeterScale.SEGMENT_COUNT) {
                val color = if (index < filled) {
                    when (StereoMeterScale.zoneForSegment(index)) {
                        MeterZone.SAFE -> palette.olive
                        MeterZone.WARNING -> palette.amber
                        MeterZone.CLIPPING -> palette.play
                    }
                } else {
                    palette.outline
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(index * segmentWidth + gap * 0.5f, 0f),
                    size = Size((segmentWidth - gap).coerceAtLeast(0f), size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                index++
            }
            val meter = meteringProvider()
            val inputRms = if (isLeft) meter.inputRmsL else meter.inputRmsR
            drawOriginalInputRmsMarker(inputRms, palette.text)
        }
    }
}

@Composable
private fun MeterScaleLabels(compact: Boolean) {
    val fontSize = if (compact) 8.sp else 9.sp
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().padding(top = 1.dp).height(if (compact) 11.dp else 13.dp)
    ) {
        ScaleTick("-54", Modifier.align(Alignment.CenterStart), fontSize)
        ScaleTick("-36", Modifier.align(Alignment.Center).offset(x = maxWidth * (-1f / 6f)), fontSize)
        ScaleTick("-18", Modifier.align(Alignment.Center).offset(x = maxWidth * (1f / 6f)), fontSize)
        ScaleTick("-6", Modifier.align(Alignment.Center).offset(x = maxWidth * (7f / 18f)), fontSize)
        ScaleTick("0", Modifier.align(Alignment.CenterEnd), fontSize)
    }
}

@Composable
private fun ScaleTick(value: String, modifier: Modifier, fontSize: androidx.compose.ui.unit.TextUnit) {
    Text(
        value,
        modifier = modifier,
        color = GainBoyColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = fontSize
    )
}

private fun formatPeakDbfs(peak: Float): String {
    if (!peak.isFinite() || peak <= 0f) return "MAX −∞ dBFS"
    val dbfs = StereoMeterScale.decibelsForAmplitude(peak)
    return "MAX " + String.format(Locale.US, "%.1f", dbfs) + " dBFS"
}

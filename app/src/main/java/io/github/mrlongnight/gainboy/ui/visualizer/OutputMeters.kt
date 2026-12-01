package io.github.mrlongnight.gainboy.ui.visualizer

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsFrame
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import java.util.Locale
import kotlinx.coroutines.flow.map

/** Two independent RMS meters with per-window peak numbers and a shared dBFS scale. */
@Composable
fun OutputMeters(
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
            compact = compact
        )
        StereoMeterRow(
            label = "R",
            rms = stereoMeter.rightRms,
            peak = stereoMeter.rightPeak,
            compact = compact
        )
        MeterScaleLabels(compact = compact)
    }
}

@Composable
private fun StereoMeterRow(
    label: String,
    rms: Float,
    peak: Float,
    compact: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                color = GainBoyColors.Text,
                fontFamily = FontFamily.Monospace,
                fontSize = if (compact) 10.sp else 11.sp
            )
            Text(
                formatPeakDbfs(peak),
                color = GainBoyColors.Olive,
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
                        MeterZone.SAFE -> GainBoyColors.Olive
                        MeterZone.WARNING -> GainBoyColors.Amber
                        MeterZone.CLIPPING -> GainBoyColors.Play
                    }
                } else {
                    GainBoyColors.Outline
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(index * segmentWidth + gap * 0.5f, 0f),
                    size = Size((segmentWidth - gap).coerceAtLeast(0f), size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                index++
            }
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

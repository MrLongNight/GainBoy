package io.github.mrlongnight.gainboy.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsFrame
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import kotlinx.coroutines.flow.map

/** Horizontal, pixel-edged L/R LED rows driven by the bounded stereo RMS event stream. */
@Composable
fun RetroMetering(
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val meterFlow = remember {
        StereoRmsEvents.flow.map { StereoRmsEvents.readLatest() }
    }
    val stereoMeter by meterFlow.collectAsStateWithLifecycle(StereoRmsFrame.EMPTY)
    val palette = currentGainBoyPalette()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
    ) {
        RetroMeterRow(
            "L", stereoMeter.leftRms, stereoMeter.leftPeak,
            meteringProvider, isLeft = true, compact = compact
        )
        RetroMeterRow(
            "R", stereoMeter.rightRms, stereoMeter.rightPeak,
            meteringProvider, isLeft = false, compact
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("-54", "-36", "-18", "-6", "0 dBFS").forEach { label ->
                Text(label, color = palette.muted, fontFamily = FontFamily.Monospace,
                    fontSize = if (compact) 8.sp else 9.sp)
            }
        }
        GainStageBar(meteringProvider)
        OutputMeterTelemetry(meteringProvider)
    }
}

@Composable
private fun RetroMeterRow(
    label: String,
    rms: Float,
    peak: Float,
    meteringProvider: () -> DspMetering,
    isLeft: Boolean,
    compact: Boolean
) {
    val palette = currentGainBoyPalette()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.text, fontFamily = FontFamily.Monospace,
            fontSize = if (compact) 10.sp else 11.sp)
        Canvas(Modifier.weight(1f).height(if (compact) 12.dp else 17.dp)) {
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
                } else palette.outline
                drawRect(color, Offset(index * segmentWidth + gap / 2f, 0f),
                    Size((segmentWidth - gap).coerceAtLeast(0f), size.height))
                index++
            }
            val peakSegments = StereoMeterScale.segmentsForRms(peak.coerceAtLeast(0f))
            val peakX = peakSegments.toFloat() / StereoMeterScale.SEGMENT_COUNT * size.width
            drawRect(palette.highlight, Offset((peakX - 1.dp.toPx()).coerceAtLeast(0f), 0f),
                Size(2.dp.toPx(), size.height))
            val meter = meteringProvider()
            val inputRms = if (isLeft) meter.inputRmsL else meter.inputRmsR
            drawOriginalInputRmsMarker(inputRms, palette.text)
        }
    }
}

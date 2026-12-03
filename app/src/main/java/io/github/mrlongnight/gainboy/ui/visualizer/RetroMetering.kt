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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsFrame
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import kotlinx.coroutines.flow.map

/** Vertical, bottom-up LED blocks driven only by the bounded stereo RMS event stream. */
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
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 5.dp)
    ) {
        Canvas(
            modifier = Modifier.fillMaxWidth().height(if (compact) 76.dp else 104.dp)
        ) {
            val meter = meteringProvider()
            val meterTop = 3.dp.toPx()
            val meterBottom = 3.dp.toPx()
            val meterHeight = (size.height - meterTop - meterBottom).coerceAtLeast(1f)
            val segmentHeight = meterHeight / StereoMeterScale.SEGMENT_COUNT
            val segmentGap = 2.dp.toPx()
            val barWidth = size.width * 0.24f
            val leftX = size.width * 0.20f
            val rightX = size.width * 0.56f
            val leftLit = StereoMeterScale.segmentsForRms(maxOf(stereoMeter.leftRms, meter.outputRmsL))
            val rightLit = StereoMeterScale.segmentsForRms(maxOf(stereoMeter.rightRms, meter.outputRmsR))

            drawRect(
                color = palette.outline,
                topLeft = Offset(leftX - 2.dp.toPx(), meterTop),
                size = Size(barWidth + 4.dp.toPx(), meterHeight)
            )
            drawRect(
                color = palette.outline,
                topLeft = Offset(rightX - 2.dp.toPx(), meterTop),
                size = Size(barWidth + 4.dp.toPx(), meterHeight)
            )

            var index = 0
            while (index < StereoMeterScale.SEGMENT_COUNT) {
                val zoneColor = when (StereoMeterScale.zoneForSegment(index)) {
                    MeterZone.SAFE -> palette.olive
                    MeterZone.WARNING -> palette.amber
                    MeterZone.CLIPPING -> palette.play
                }
                val y = size.height - meterBottom - (index + 1) * segmentHeight
                val ledSize = Size(barWidth, (segmentHeight - segmentGap).coerceAtLeast(1f))
                drawRect(
                    color = if (index < leftLit) zoneColor else palette.card,
                    topLeft = Offset(leftX, y + segmentGap * 0.5f),
                    size = ledSize
                )
                drawRect(
                    color = if (index < rightLit) zoneColor else palette.card,
                    topLeft = Offset(rightX, y + segmentGap * 0.5f),
                    size = ledSize
                )
                index++
            }

            val peakLeft = stereoMeter.leftPeak.coerceAtLeast(0f)
            val peakRight = stereoMeter.rightPeak.coerceAtLeast(0f)
            val peakYLeft = size.height - meterBottom -
                (StereoMeterScale.segmentsForRms(peakLeft).toFloat() /
                    StereoMeterScale.SEGMENT_COUNT) * meterHeight
            val peakYRight = size.height - meterBottom -
                (StereoMeterScale.segmentsForRms(peakRight).toFloat() /
                    StereoMeterScale.SEGMENT_COUNT) * meterHeight
            drawLine(
                color = palette.highlight,
                start = Offset(leftX - 2.dp.toPx(), peakYLeft),
                end = Offset(leftX + barWidth + 2.dp.toPx(), peakYLeft),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = palette.highlight,
                start = Offset(rightX - 2.dp.toPx(), peakYRight),
                end = Offset(rightX + barWidth + 2.dp.toPx(), peakYRight),
                strokeWidth = 2.dp.toPx()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("L", color = palette.text, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            Text(
                "−54       −36       −18       −6       0 dBFS",
                color = palette.muted,
                fontFamily = FontFamily.Monospace,
                fontSize = if (compact) 8.sp else 9.sp,
                textAlign = TextAlign.Center
            )
            Text("R", color = palette.text, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        }
        OutputMeterTelemetry(meteringProvider)
    }
}

package io.github.mrlongnight.gainboy.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mrlongnight.gainboy.dsp.model.StereoRmsEvents
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import kotlinx.coroutines.flow.map

/** Two independent 24-segment RMS meters, driven by the bounded DSP event stream. */
@Composable
fun OutputMeters(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val rmsFlow = remember {
        StereoRmsEvents.flow.map { sample -> StereoRmsValues(sample[0], sample[1]) }
    }
    val stereoRms by rmsFlow.collectAsStateWithLifecycle(StereoRmsValues.EMPTY)

    Column(
        modifier = modifier.padding(vertical = if (compact) 2.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp)
    ) {
        StereoMeterRow(label = "L", rms = stereoRms.left, compact = compact)
        StereoMeterRow(label = "R", rms = stereoRms.right, compact = compact)
    }
}

@Composable
private fun StereoMeterRow(
    label: String,
    rms: Float,
    compact: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = GainBoyColors.Text, modifier = Modifier.width(22.dp))
        Canvas(
            modifier = Modifier.weight(1f).height(if (compact) 12.dp else 18.dp)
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

private data class StereoRmsValues(val left: Float, val right: Float) {
    companion object {
        val EMPTY = StereoRmsValues(0f, 0f)
    }
}

package io.github.mrlongnight.gainboy.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.dsp.model.GainPolicy
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Signed gain scale; splitGain=true renders the fixed pre-gain and applied trim separately. */
@Composable
internal fun GainStageBar(
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier,
    splitGain: Boolean = false
) {
    val palette = currentGainBoyPalette()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("GAIN", color = palette.text, fontSize = 9.sp)
            Text(
                if (splitGain) "PRE / TRIM" else "TOTAL",
                color = palette.muted,
                fontSize = 9.sp
            )
        }
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val meter = meteringProvider()
            val trimDb = meter.trimGainDb.takeIf { it.isFinite() } ?: 0f
            val preGainDb = GainPolicy.PRE_GAIN_DB
            val totalGainDb = GainPolicy.clampTotalGainDb(preGainDb + trimDb)
            val rangeDb = GainPolicy.MAX_TOTAL_GAIN_DB - GainPolicy.MIN_TOTAL_GAIN_DB
            val zeroX = size.width * (-GainPolicy.MIN_TOTAL_GAIN_DB / rangeDb)
            val preGainX = size.width * ((preGainDb - GainPolicy.MIN_TOTAL_GAIN_DB) / rangeDb)
            val totalGainX = size.width * ((totalGainDb - GainPolicy.MIN_TOTAL_GAIN_DB) / rangeDb)

            drawRect(palette.outline, Offset.Zero, Size(size.width, size.height))
            if (splitGain) {
                val preLeft = min(zeroX, preGainX)
                drawRect(palette.olive, Offset(preLeft, 0f),
                    Size(abs(preGainX - zeroX), size.height))
                val trimLeft = min(preGainX, totalGainX)
                drawRect(palette.amber, Offset(trimLeft, 0f),
                    Size(abs(totalGainX - preGainX), size.height))
            } else {
                val totalLeft = min(zeroX, totalGainX)
                drawRect(palette.olive, Offset(totalLeft, 0f),
                    Size(abs(totalGainX - zeroX), size.height))
            }
            val zeroMarkerWidth = 2.dp.toPx()
            val markerLeft = (zeroX - zeroMarkerWidth / 2f)
                .coerceIn(0f, max(0f, size.width - zeroMarkerWidth))
            drawRect(palette.text, Offset(markerLeft, 0f),
                Size(zeroMarkerWidth, size.height))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            GainScaleLabel("−12")
            GainScaleLabel("−6")
            GainScaleLabel("0")
            GainScaleLabel("+6")
            GainScaleLabel("+12")
            GainScaleLabel("+18 dB")
        }
    }
}

@Composable
private fun GainScaleLabel(value: String) {
    Text(
        value,
        color = currentGainBoyPalette().muted,
        fontSize = 8.sp,
        textAlign = TextAlign.Center
    )
}

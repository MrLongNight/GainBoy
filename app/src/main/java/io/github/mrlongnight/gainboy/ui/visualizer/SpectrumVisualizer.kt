package io.github.mrlongnight.gainboy.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.dsp.math.FftEngine
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import kotlinx.coroutines.isActive
import kotlin.math.max
import kotlin.math.log10

@Composable
fun SpectrumVisualizer(
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val palette = currentGainBoyPalette()
    val peakHold = remember { FloatArray(64) }
    val framePulse = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) withFrameNanos { framePulse.intValue++ }
    }

    Canvas(modifier.fillMaxWidth().height(if (compact) 54.dp else 148.dp)) {
        @Suppress("UNUSED_VARIABLE") val frame = framePulse.intValue
        val bins = meteringProvider().fftBins
        val count = minOf(bins.size, peakHold.size)
        if (count == 0) return@Canvas
        val barWidth = size.width / count
        val top = size.height * 0.08f
        val barHeight = size.height * 0.88f
        var index = 0
        while (index < count) {
            val magnitude = bins[index].coerceAtLeast(1e-6f)
            val db = (20f * log10(magnitude)).coerceIn(-72f, 0f)
            val filled = VisualizerUtils.dbToSegments(db, 12)
            val hold = peakHold[index]
            peakHold[index] = if (filled > hold) filled.toFloat() else max(0f, hold - 0.12f)
            val color = if (index < FftEngine.SUB_BASS_DISPLAY_BINS) palette.olive else palette.olive.copy(alpha = 0.82f)
            VisualizerUtils.run {
                drawSegments(index * barWidth, top, barWidth, barHeight, 12, filled, color)
            }
            val peakY = top + barHeight - (peakHold[index] / 12f) * barHeight
            drawLine(
                color = palette.amber,
                start = androidx.compose.ui.geometry.Offset(index * barWidth, peakY),
                end = androidx.compose.ui.geometry.Offset((index + 1) * barWidth - 2f, peakY),
                strokeWidth = 2f
            )
            index++
        }
    }
}
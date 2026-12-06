package io.github.mrlongnight.gainboy.ui.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import kotlin.math.roundToInt

/** Raised, square button with a hard two-tone bevel instead of a soft Material shadow. */
@Composable
fun RetroButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    play: Boolean = false,
    enabled: Boolean = true
) {
    val palette = currentGainBoyPalette()
    val baseColor = when {
        play -> palette.play
        active -> palette.olive
        else -> palette.card
    }
    val background = baseColor.copy(alpha = if (enabled) 1f else 0.45f)
    val foreground = if (active && !play) palette.background else palette.text

    Box(
        modifier = modifier
            .drawBehind {
                val bevel = 2.dp.toPx()
                drawRect(background)
                drawRect(palette.highlight, Offset.Zero, Size(size.width, bevel))
                drawRect(palette.highlight, Offset.Zero, Size(bevel, size.height))
                drawRect(
                    palette.shadow,
                    Offset(0f, size.height - bevel),
                    Size(size.width, bevel)
                )
                drawRect(
                    palette.shadow,
                    Offset(size.width - bevel, 0f),
                    Size(bevel, size.height)
                )
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = foreground, style = MaterialTheme.typography.labelLarge)
    }
}

/** Segmented track and a square thumb, fully drawn in Compose. */
@Composable
fun RetroSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true
) {
    val palette = currentGainBoyPalette()
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val start = valueRange.start
    val end = valueRange.endInclusive
    val fraction = if (start.isFinite() && end.isFinite() && end > start) {
        ((value.coerceIn(start, end) - start) / (end - start)).coerceIn(0f, 1f)
    } else {
        0f
    }
    val alpha = if (enabled) 1f else 0.4f

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .pointerInput(enabled, valueRange, steps) {
                if (enabled) {
                    val inset = 12.dp.toPx()
                    val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                    fun emit(x: Float) {
                        currentOnValueChange(
                            retroSliderValueAtFraction((x - inset) / trackWidth, valueRange, steps)
                        )
                    }
                    detectTapGestures(onTap = { emit(it.x) })
                }
            }
            .pointerInput(enabled, valueRange, steps) {
                if (enabled) {
                    val inset = 12.dp.toPx()
                    val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                    fun emit(x: Float) {
                        currentOnValueChange(
                            retroSliderValueAtFraction((x - inset) / trackWidth, valueRange, steps)
                        )
                    }
                    detectDragGestures(
                        onDragStart = { emit(it.x) },
                        onDrag = { change, _ ->
                            change.consume()
                            emit(change.position.x)
                        }
                    )
                }
            }
    ) {
        val trackInset = 12.dp.toPx()
        val trackWidth = (size.width - trackInset * 2f).coerceAtLeast(1f)
        val trackHeight = 8.dp.toPx()
        val trackTop = (size.height - trackHeight) * 0.5f
        val segmentCount = 24
        val litSegments = (fraction * segmentCount).toInt().coerceIn(0, segmentCount)
        val segmentWidth = trackWidth / segmentCount
        val gap = 2.dp.toPx()

        var index = 0
        while (index < segmentCount) {
            drawRect(
                color = (if (index < litSegments) palette.olive else palette.outline)
                    .copy(alpha = alpha),
                topLeft = Offset(trackInset + index * segmentWidth + gap * 0.5f, trackTop),
                size = Size((segmentWidth - gap).coerceAtLeast(0f), trackHeight)
            )
            index++
        }

        val thumbX = trackInset + fraction * trackWidth
        val thumbWidth = 14.dp.toPx()
        val thumbHeight = 23.dp.toPx()
        val thumbLeft = thumbX - thumbWidth * 0.5f
        val thumbTop = (size.height - thumbHeight) * 0.5f
        val bevel = 2.dp.toPx()
        drawRect(
            palette.shadow.copy(alpha = alpha),
            Offset(thumbLeft + bevel, thumbTop + bevel),
            Size(thumbWidth, thumbHeight)
        )
        drawRect(
            palette.highlight.copy(alpha = alpha),
            Offset(thumbLeft, thumbTop),
            Size(thumbWidth - bevel, thumbHeight - bevel)
        )
        drawRect(
            palette.olive.copy(alpha = alpha),
            Offset(thumbLeft + bevel, thumbTop + bevel),
            Size(thumbWidth - bevel * 2f, thumbHeight - bevel * 2f)
        )
    }
}

/** Maps a pointer position to the selected slider value, including discrete steps. */
internal fun retroSliderValueAtFraction(
    fraction: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int
): Float {
    val start = valueRange.start
    val end = valueRange.endInclusive
    if (!start.isFinite() || !end.isFinite() || end <= start) return start

    val safeFraction = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
    val normalized = if (steps > 0) {
        val intervalCount = (steps + 1).toFloat()
        (safeFraction * intervalCount).roundToInt().coerceIn(0, steps + 1) / intervalCount
    } else {
        safeFraction
    }
    return (start + (end - start) * normalized).coerceIn(start, end)
}

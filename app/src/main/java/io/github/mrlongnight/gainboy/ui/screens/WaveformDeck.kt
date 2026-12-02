package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import io.github.mrlongnight.gainboy.dsp.model.DspMetering
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.state.WaveformState
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import java.util.Locale
import kotlin.math.abs

@Composable
fun WaveformDeck(
    state: PlayerUiState,
    waveform: WaveformState,
    viewModel: PlayerViewModel,
    meteringProvider: () -> DspMetering,
    modifier: Modifier = Modifier
) {
    val duration = state.durationMs.coerceAtLeast(0L)
    val windowStart = waveform.windowStartMs
    val windowEnd = waveform.windowEndMs.takeIf { it > windowStart } ?: duration
    val windowDuration = (windowEnd - windowStart).coerceAtLeast(0L)
    val progress = if (windowDuration > 0L) {
        ((state.positionMs - windowStart).toFloat() / windowDuration).coerceIn(0f, 1f)
    } else 0f
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = GainBoyColors.Card)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutputMeters(meteringProvider = meteringProvider, compact = true)
            Text(state.trackTitle, color = GainBoyColors.Text, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDeckTime(state.positionMs), color = GainBoyColors.Olive)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Text(formatDeckTime(state.durationMs), color = GainBoyColors.Muted)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .pointerInput(duration, windowStart, windowDuration) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downX = down.position.x
                            val downY = down.position.y
                            var lastX = downX
                            var horizontalScrub = false
                            var verticalScroll = false
                            var totalX = 0f
                            var totalY = 0f
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.first()
                                lastX = change.position.x
                                totalX = lastX - downX
                                totalY = change.position.y - downY
                                if (!horizontalScrub && !verticalScroll &&
                                    (abs(totalX) > touchSlop || abs(totalY) > touchSlop)
                                ) {
                                    horizontalScrub = abs(totalX) > abs(totalY)
                                    verticalScroll = !horizontalScrub
                                }
                                if (horizontalScrub && !change.isConsumed) {
                                    change.consume()
                                    if (duration > 0L && size.width > 0) {
                                        viewModel.seekTo(windowStart + (lastX / size.width * windowDuration).toLong())
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (!horizontalScrub && !verticalScroll &&
                                totalX * totalX + totalY * totalY <= touchSlop * touchSlop &&
                                duration > 0L && size.width > 0
                            ) {
                                viewModel.seekTo(windowStart + (lastX / size.width * windowDuration).toLong())
                            }
                        }
                    }
            ) {
                val bars = waveform.bars
                if (bars.isEmpty()) {
                    val y = size.height / 2f
                    drawLine(GainBoyColors.Outline, Offset(0f, y), Offset(size.width, y), 2f)
                } else {
                    val gap = 2f
                    val barWidth = (size.width - gap * (bars.size - 1)) / bars.size
                    for (index in bars.indices) {
                        val value = bars[index].coerceIn(0.025f, 1f)
                        val barHeight = (size.height * 0.88f * value).coerceAtLeast(3f)
                        val x = index * (barWidth + gap) + barWidth / 2f
                        val color = if (index.toFloat() / bars.size <= progress) GainBoyColors.Olive else GainBoyColors.Outline
                        drawLine(
                            color = color,
                            start = Offset(x, (size.height - barHeight) / 2f),
                            end = Offset(x, (size.height + barHeight) / 2f),
                            strokeWidth = barWidth.coerceAtLeast(1f),
                            cap = StrokeCap.Round
                        )
                    }
                    val cursorX = size.width * progress.coerceIn(0f, 1f)
                    drawLine(
                        color = GainBoyColors.Play,
                        start = Offset(cursorX, 0f),
                        end = Offset(cursorX, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
            if (windowEnd > windowStart) {
                Text(
                    "DETAILAUSSCHNITT ${formatDeckTime(windowStart)} – ${formatDeckTime(windowEnd)}",
                    color = GainBoyColors.Muted
                )
            }
            if (waveform.loading) Text("Waveform wird aus Audiodaten aufgebaut …", color = GainBoyColors.Muted)
            waveform.error?.let { Text(it, color = GainBoyColors.Amber) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TactileChip("PREV", onClick = viewModel::previous)
                TactileChip("−30s", onClick = viewModel::skipBack30Seconds)
                TactileChip(
                    if (state.isPlaying) "PAUSE" else "PLAY",
                    active = true,
                    play = true,
                    onClick = viewModel::playPause
                )
                TactileChip("+30s", onClick = viewModel::skipForward30Seconds)
                TactileChip("NEXT", onClick = viewModel::next)
            }
        }
    }
}

private fun formatDeckTime(value: Long): String {
    val seconds = value.coerceAtLeast(0L) / 1000L
    return if (seconds >= 3600L) {
        String.format(Locale.US, "%d:%02d:%02d", seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L)
    } else {
        String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L)
    }
}

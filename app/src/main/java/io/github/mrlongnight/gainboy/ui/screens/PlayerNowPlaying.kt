package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mrlongnight.gainboy.data.AudioWaveformWindowPlanner
import io.github.mrlongnight.gainboy.ui.controls.TactileChip
import io.github.mrlongnight.gainboy.ui.state.ArtworkState
import io.github.mrlongnight.gainboy.ui.state.PlayerUiState
import io.github.mrlongnight.gainboy.ui.state.PlayerViewModel
import io.github.mrlongnight.gainboy.ui.state.WaveformState
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.currentGainBoyPalette
import io.github.mrlongnight.gainboy.ui.theme.isRetroGbc
import io.github.mrlongnight.gainboy.ui.visualizer.OutputMeters
import io.github.mrlongnight.gainboy.ui.visualizer.RetroMetering
import java.util.Locale

@Composable
fun PlayerNowPlaying(
    state: PlayerUiState,
    waveform: WaveformState,
    artwork: ArtworkState,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val retro = isRetroGbc()
    val palette = currentGainBoyPalette()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        colors = CardDefaults.cardColors(containerColor = GainBoyColors.Card)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
            ) {
                val coverSize = minOf(maxWidth * 0.38f, 144.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val bitmap = artwork.bitmap
                    Box(
                        modifier = Modifier.size(coverSize)
                            .background(GainBoyColors.Background)
                            .drawBehind {
                                if (retro) {
                                    val frame = 5.dp.toPx()
                                    drawRect(palette.outline)
                                    drawRect(
                                        palette.olive,
                                        topLeft = androidx.compose.ui.geometry.Offset(frame, frame),
                                        size = androidx.compose.ui.geometry.Size(
                                            size.width - frame * 2f,
                                            size.height - frame * 2f
                                        )
                                    )
                                }
                            }.padding(if (retro) 8.dp else 0.dp)
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Album-Cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(coverSize),
                                shape = RoundedCornerShape(0.dp),
                                color = GainBoyColors.Background
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("♫", color = GainBoyColors.Olive, fontSize = 56.sp)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                state.trackTitle,
                                color = GainBoyColors.Text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.trackArtist.isNotBlank()) {
                                Text(
                                    state.trackArtist,
                                    color = GainBoyColors.Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                formatPlayerTime(state.positionMs),
                                color = GainBoyColors.Olive,
                                fontSize = 12.sp
                            )
                            TactileChip(
                                if (state.isPlaying) "Pause" else "Start",
                                active = true,
                                play = state.isPlaying,
                                onClick = viewModel::playPause
                            )
                            Text(
                                formatPlayerTime(state.durationMs),
                                color = GainBoyColors.Muted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // The playhead stays in the middle and the waveform moves underneath it.
            val boundedDurationMs = state.durationMs.coerceAtLeast(0L)
            val visibleDurationMs = minOf(
                state.waveformWindowDurationMs.coerceIn(
                    AudioWaveformWindowPlanner.MIN_PLAYBACK_WINDOW_MS,
                    AudioWaveformWindowPlanner.MAX_PLAYBACK_WINDOW_MS
                ),
                boundedDurationMs
            )
            val smoothPosition by animateFloatAsState(
                targetValue = state.positionMs.toFloat(),
                animationSpec = tween(durationMillis = 250, easing = LinearEasing),
                label = "waveformPosition"
            )
            val visibleStartMs = smoothPosition.toLong() - visibleDurationMs / 2L
            val visibleEndMs = visibleStartMs + visibleDurationMs
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WELLENFORM · LIVE-AUSSCHNITT", color = palette.olive, fontSize = 10.sp)
                    Text(
                        "${formatPlayerTime(visibleStartMs)} – " +
                            formatPlayerTime(visibleEndMs.coerceAtMost(boundedDurationMs)),
                        color = palette.muted,
                        fontSize = 10.sp
                    )
                }
                WaveformStrip(
                    waveform = waveform,
                    durationMs = state.durationMs,
                    positionMs = smoothPosition.toLong(),
                    windowStartMs = visibleStartMs,
                    windowEndMs = visibleEndMs,
                    onSeek = viewModel::seekTo
                )
                if (waveform.loading && waveform.bars.isEmpty()) {
                    Text("Wellenform wird analysiert …", color = palette.muted, fontSize = 10.sp)
                }
                waveform.error?.let { Text(it, color = palette.amber, fontSize = 10.sp) }
            }

            if (isRetroGbc()) {
                RetroMetering(
                    meteringProvider = viewModel::readMeteringSnapshot,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    compact = true
                )
            } else {
                OutputMeters(
                    meteringProvider = viewModel::readMeteringSnapshot,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    compact = true
                )
            }
        }
    }
}

@Composable
private fun WaveformStrip(
    waveform: WaveformState,
    durationMs: Long,
    positionMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
    onSeek: (Long) -> Unit
) {
    val palette = currentGainBoyPalette()
    val boundedDurationMs = durationMs.coerceAtLeast(0L)
    val progress = AudioWaveformWindowPlanner.progressForPosition(
        windowStartMs = windowStartMs,
        windowEndMs = windowEndMs,
        positionMs = positionMs
    )
    val retro = isRetroGbc()
    // Gestures read the latest values without restarting while the waveform scrolls.
    val latestStartMs by rememberUpdatedState(windowStartMs)
    val latestEndMs by rememberUpdatedState(windowEndMs)
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestDurationMs by rememberUpdatedState(boundedDurationMs)
    val latestOnSeek by rememberUpdatedState(onSeek)
    Canvas(
        modifier = Modifier.fillMaxWidth()
            .height(64.dp)
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (latestEndMs > latestStartMs && size.width > 0) {
                        latestOnSeek(
                            AudioWaveformWindowPlanner.positionAtFraction(
                                latestStartMs,
                                latestEndMs,
                                offset.x / size.width
                            ).coerceIn(0L, latestDurationMs)
                        )
                    }
                }
            }
            .pointerInput(Unit) {
                var targetMs = 0.0
                detectHorizontalDragGestures(
                    onDragStart = { targetMs = latestPositionMs.toDouble() },
                    onHorizontalDrag = { change, dragAmount ->
                        if (latestEndMs > latestStartMs && size.width > 0) {
                            change.consume()
                            // Dragging moves the tape: left goes forward, right goes back.
                            val msPerPixel = (latestEndMs - latestStartMs).toDouble() / size.width
                            targetMs = (targetMs - dragAmount * msPerPixel)
                                .coerceIn(0.0, latestDurationMs.toDouble())
                            latestOnSeek(targetMs.toLong())
                        }
                    }
                )
            }
    ) {
        if (retro) {
            drawRect(palette.card)
            val frame = 3.dp.toPx()
            drawRect(palette.olive, size = androidx.compose.ui.geometry.Size(size.width, frame))
            drawRect(
                palette.olive,
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - frame),
                size = androidx.compose.ui.geometry.Size(size.width, frame)
            )
        }
        val bars = waveform.bars
        val visibleMs = (windowEndMs - windowStartMs).toFloat()
        val blockMs = (waveform.windowEndMs - waveform.windowStartMs).toFloat()
        if (bars.isEmpty() || visibleMs <= 0f || blockMs <= 0f) {
            drawLine(
                color = palette.outline,
                start = androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
                end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        } else {
            val barMs = blockMs / bars.size
            val slot = size.width * barMs / visibleMs
            for (index in bars.indices) {
                val centerMs = waveform.windowStartMs + ((index + 0.5f) * barMs).toLong()
                val x = size.width * (centerMs - windowStartMs) / visibleMs
                if (x < -slot || x > size.width + slot) continue
                val amplitude = bars[index].coerceIn(0.025f, 1f)
                val height = (size.height * 0.9f * amplitude).coerceAtLeast(3.dp.toPx())
                val color = if (centerMs <= positionMs) {
                    palette.olive
                } else {
                    palette.outline
                }
                if (retro) {
                    val pixelWidth = (slot * 0.72f).coerceAtLeast(2.dp.toPx())
                    drawRect(
                        color = color,
                        topLeft = androidx.compose.ui.geometry.Offset(
                            x - pixelWidth / 2f,
                            (size.height - height) / 2f
                        ),
                        size = androidx.compose.ui.geometry.Size(pixelWidth, height)
                    )
                } else {
                    drawLine(
                        color = color,
                        start = androidx.compose.ui.geometry.Offset(x, (size.height - height) / 2f),
                        end = androidx.compose.ui.geometry.Offset(x, (size.height + height) / 2f),
                        strokeWidth = (slot * 0.68f).coerceAtLeast(1.dp.toPx()),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        val cursorX = size.width * progress
        drawLine(
            color = palette.play,
            start = androidx.compose.ui.geometry.Offset(cursorX, 0f),
            end = androidx.compose.ui.geometry.Offset(cursorX, size.height),
            strokeWidth = 2.dp.toPx()
        )
    }
}

private fun formatPlayerTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1000L
    return if (seconds >= 3600L) {
        String.format(Locale.US, "%d:%02d:%02d", seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L)
    } else {
        String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L)
    }
}

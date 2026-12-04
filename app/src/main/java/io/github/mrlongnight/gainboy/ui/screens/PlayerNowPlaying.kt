package io.github.mrlongnight.gainboy.ui.screens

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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                        verticalArrangement = Arrangement.spacedBy(7.dp)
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(formatPlayerTime(state.positionMs), color = GainBoyColors.Olive)
                            Spacer(Modifier.weight(1f))
                            Text(formatPlayerTime(state.durationMs), color = GainBoyColors.Muted)
                        }

                    }
                }
            }

            val visibleStartMs = waveform.windowStartMs.coerceIn(0L, state.durationMs.coerceAtLeast(0L))
            val visibleEndMs = waveform.windowEndMs
                .takeIf { it > visibleStartMs }
                ?.coerceAtMost(state.durationMs.coerceAtLeast(0L))
                ?: state.durationMs.coerceAtLeast(0L)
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
                        "${formatPlayerTime(visibleStartMs)} – ${formatPlayerTime(visibleEndMs)}",
                        color = palette.muted,
                        fontSize = 10.sp
                    )
                }
                WaveformStrip(
                    waveform = waveform,
                    durationMs = state.durationMs,
                    positionMs = state.positionMs,
                    windowStartMs = visibleStartMs,
                    windowEndMs = visibleEndMs,
                    onSeek = viewModel::seekTo
                )
                if (waveform.loading) {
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

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TactileChip("Zurück", onClick = viewModel::previous)
                TactileChip("−30s", onClick = viewModel::skipBack30Seconds)
                TactileChip(
                    if (state.isPlaying) "Pause" else "Start",
                    active = true,
                    play = state.isPlaying,
                    onClick = viewModel::playPause
                )
                TactileChip("+30s", onClick = viewModel::skipForward30Seconds)
                TactileChip("Weiter", onClick = viewModel::next)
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
    val safeStartMs = windowStartMs.coerceIn(0L, boundedDurationMs)
    val safeEndMs = windowEndMs.coerceIn(safeStartMs, boundedDurationMs)
    val progress = AudioWaveformWindowPlanner.progressForPosition(
        windowStartMs = safeStartMs,
        windowEndMs = safeEndMs,
        positionMs = positionMs
    )
    val retro = isRetroGbc()
    Canvas(
        modifier = Modifier.fillMaxWidth()
            .height(64.dp)
            .pointerInput(safeStartMs, safeEndMs) {
                detectTapGestures { offset ->
                    if (safeEndMs > safeStartMs && size.width > 0) {
                        onSeek(
                            AudioWaveformWindowPlanner.positionAtFraction(
                                safeStartMs,
                                safeEndMs,
                                offset.x / size.width
                            )
                        )
                    }
                }
            }
            .pointerInput(safeStartMs, safeEndMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (safeEndMs > safeStartMs && size.width > 0) {
                            onSeek(
                                AudioWaveformWindowPlanner.positionAtFraction(
                                    safeStartMs,
                                    safeEndMs,
                                    offset.x / size.width
                                )
                            )
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (safeEndMs > safeStartMs && size.width > 0) {
                            change.consume()
                            onSeek(
                                AudioWaveformWindowPlanner.positionAtFraction(
                                    safeStartMs,
                                    safeEndMs,
                                    change.position.x / size.width
                                )
                            )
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
        if (bars.isEmpty()) {
            drawLine(
                color = palette.outline,
                start = androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
                end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        } else {
            val slot = size.width / bars.size
            for (index in bars.indices) {
                val amplitude = bars[index].coerceIn(0.025f, 1f)
                val height = (size.height * 0.9f * amplitude).coerceAtLeast(3.dp.toPx())
                val x = (index + 0.5f) * slot
                val color = if ((index + 0.5f) / bars.size <= progress) {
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
            val cursorX = size.width * progress
            drawLine(
                color = palette.play,
                start = androidx.compose.ui.geometry.Offset(cursorX, 0f),
                end = androidx.compose.ui.geometry.Offset(cursorX, size.height),
                strokeWidth = 2.dp.toPx()
            )
        }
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

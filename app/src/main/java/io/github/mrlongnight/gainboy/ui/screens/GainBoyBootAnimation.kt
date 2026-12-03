package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.isRetroGbc
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal object GainBoyBootAnimationTiming {
    const val POWER_ON_MS = 300L
    const val SUBTITLE_MS = 200L
    const val LOGO_START_OFFSET_MS = 100L
    const val LOGO_REVEAL_MS = 900L
    const val SETTLE_MS = 200L
    const val HOLD_MS = 500L
    const val EXIT_MS = 200L
    const val LOGO_PHASE_DURATION_MS = 2_200L
    const val GAME_INTRO_DURATION_MS = 6_500L
    const val TOTAL_DURATION_MS = LOGO_PHASE_DURATION_MS + GAME_INTRO_DURATION_MS
}

@Composable
fun GainBoyBootAnimation(
    bootSoundEnabled: Boolean,
    onChime: suspend () -> Unit,
    onGameIntroSound: suspend () -> Unit,
    onFinished: () -> Unit
) {
    val backgroundAlpha = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val logoReveal = remember { Animatable(0f) }
    val settledAlpha = remember { Animatable(0f) }
    val logoScreenAlpha = remember { Animatable(1f) }
    val ledAlpha = remember { Animatable(0f) }
    val introProgress = remember { Animatable(0f) }
    val interactionSource = remember { MutableInteractionSource() }
    var showGameIntro by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val rainbow = remember {
        Brush.horizontalGradient(
            listOf(Color(0xFF35A853), Color(0xFFF3D23B), Color(0xFFF28C28),
                Color(0xFFE74747), Color(0xFF3977D5))
        )
    }
    val backgroundColor = if (isRetroGbc()) {
        lerp(Color(0xFFD8D9D0), Color(0xFFF2F3EA), backgroundAlpha.value)
    } else GainBoyColors.Background

    LaunchedEffect(Unit) {
        backgroundAlpha.animateTo(1f, tween(GainBoyBootAnimationTiming.POWER_ON_MS.toInt()))
        coroutineScope {
            if (bootSoundEnabled) launch { onChime() }
            launch {
                ledAlpha.animateTo(1f, tween(90))
                delay(120)
                ledAlpha.animateTo(0.35f, tween(90))
            }
            launch { subtitleAlpha.animateTo(1f, tween(GainBoyBootAnimationTiming.SUBTITLE_MS.toInt())) }
            delay(GainBoyBootAnimationTiming.LOGO_START_OFFSET_MS)
            logoReveal.animateTo(1f, tween(GainBoyBootAnimationTiming.LOGO_REVEAL_MS.toInt()))
        }
        settledAlpha.animateTo(1f, tween(GainBoyBootAnimationTiming.SETTLE_MS.toInt()))
        delay(GainBoyBootAnimationTiming.HOLD_MS)
        logoScreenAlpha.animateTo(0f, tween(GainBoyBootAnimationTiming.EXIT_MS.toInt()))
        showGameIntro = true
        coroutineScope {
            if (bootSoundEnabled) launch { onGameIntroSound() }
            introProgress.animateTo(1f, tween(GainBoyBootAnimationTiming.GAME_INTRO_DURATION_MS.toInt()))
        }
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    Box(
        Modifier.fillMaxSize().background(backgroundColor).clickable(
            interactionSource = interactionSource, indication = null
        ) {
            if (!finished) {
                finished = true
                onFinished()
            }
        },
        contentAlignment = Alignment.Center
    ) {
        if (showGameIntro) {
            GameBoyGameIntro(introProgress.value)
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = logoScreenAlpha.value },
                contentAlignment = Alignment.Center) {
                val style = TextStyle(
                    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic, fontSize = 48.sp, letterSpacing = (-2).sp
                )
                Box(Modifier.clipToBounds().drawWithContent {
                    clipRect(right = size.width * logoReveal.value) { this@drawWithContent.drawContent() }
                }) {
                    Text("GAINBOY", style = style.copy(brush = rainbow))
                    Text("GAINBOY", style = style.copy(color = Color(0xFF1E5BB8)),
                        modifier = Modifier.graphicsLayer { alpha = settledAlpha.value })
                }
                Text("SMART AUDIO BOOST", color = Color(0xFF2B2B2B),
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    fontSize = 11.sp, letterSpacing = 2.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp)
                        .graphicsLayer { alpha = subtitleAlpha.value })
                Box(Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 30.dp)
                    .size(8.dp).clip(CircleShape).background(Color(0xFFE53935))
                    .graphicsLayer { alpha = ledAlpha.value })
            }
        }
    }
}

@Composable
private fun GameBoyGameIntro(progress: Float) {
    val alpha = minOf((progress / 0.035f).coerceIn(0f, 1f),
        ((1f - progress) / 0.045f).coerceIn(0f, 1f))
    val accent = Color(0xFF56E0B5)
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }
        .background(Color(0xFF10172E)).padding(horizontal = 18.dp, vertical = 28.dp)
        .border(4.dp, accent).padding(5.dp).border(2.dp, Color(0xFFF06B9A))
        .padding(6.dp).background(Color(0xFF182B50)), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("GAINBOY", color = Color(0xFFFFF1C7), fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black, fontSize = 27.sp, letterSpacing = 5.sp)
            Text("COLOR QUEST  /  AUDIO WORLD", color = Color(0xFFFFD166),
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                fontSize = 9.sp, letterSpacing = 1.sp)
            Canvas(Modifier.fillMaxWidth().height(180.dp).border(2.dp, Color(0xFF0A142A))) {
                scale(size.width / 160f, size.height / 96f, pivot = Offset.Zero) {
                    drawPixel(0, 0, 160, 96, Color(0xFF315D91))
                    for (i in 0..10) drawPixel(8 + i * 14, 8 + (i % 3) * 7, 2, 2, Color(0xFFFFE6A6))
                    drawPixel(126, 12, 12, 12, Color(0xFFFFD166))
                    drawPixel(122, 16, 20, 4, Color(0xFFFFD166))
                    val cloud = (progress * 42f).toInt() % 110
                    drawPixel(18 + cloud, 20, 12, 4, Color(0xFFB7D9D5))
                    drawPixel(22 + cloud, 16, 7, 4, Color(0xFFB7D9D5))
                    drawPixel(30 + cloud, 20, 6, 4, Color(0xFFB7D9D5))
                    drawPixel(0, 47, 42, 17, Color(0xFF355C75))
                    drawPixel(28, 40, 35, 24, Color(0xFF355C75))
                    drawPixel(62, 46, 34, 18, Color(0xFF355C75))
                    drawPixel(96, 38, 42, 26, Color(0xFF355C75))
                    drawPixel(0, 54, 160, 18, Color(0xFF5C9B65))
                    drawPixel(0, 61, 160, 11, Color(0xFF367D58))
                    drawPixel(0, 72, 160, 24, Color(0xFF244D54))
                    drawPixel(0, 74, 160, 3, Color(0xFF4F9B83))
                    for (i in 0..19) drawPixel(i * 9, 57 + (i % 3) * 4, 3, 3, Color(0xFFB7C96A))
                    drawPixel(78, 70, 18, 26, Color(0xFF397EB0))
                    drawPixel(72, 70, 30, 4, Color(0xFF79C7C1))
                    drawPixel(82, 78, 10, 3, Color(0xFF9ADBD0))
                    drawPixel(75, 88, 27, 4, Color(0xFF315F87))
                    val x = 12 + (progress * 112f).toInt()
                    val bob = if ((progress * 18f).toInt() % 2 == 0) 0 else 2
                    drawPixel(x - 2, 79, 12, 3, Color(0xFF183D43))
                    drawPixel(x + 1, 62 + bob, 6, 8, Color(0xFFF0B56D))
                    drawPixel(x, 59 + bob, 8, 5, Color(0xFF243B69))
                    drawPixel(x + 2, 60 + bob, 2, 2, Color(0xFFFFE6A6))
                    drawPixel(x + 1, 70 + bob, 3, 6, Color(0xFFDF5D78))
                    drawPixel(x - 1, 75 + bob, 4, 3, Color(0xFF25334F))
                    drawPixel(x + 4, 75 + bob, 4, 3, Color(0xFF25334F))
                    drawPixel(0, 93, 160, 3, Color(0xFF152A3A))
                }
            }
            Text(if ((progress * 5f).toInt() % 2 == 0) "PRESS START" else "             ",
                color = accent, fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 3.sp)
            Canvas(Modifier.fillMaxWidth().height(7.dp).padding(horizontal = 12.dp)) {
                val count = 20
                val gap = 2f
                val segmentWidth = (size.width - gap * (count - 1)) / count
                val active = (progress.coerceIn(0f, 1f) * count).toInt()
                for (i in 0 until count) {
                    val color = if (i < active) {
                        if (i % 4 == 0) Color(0xFFFFD166) else accent
                    } else Color(0xFF263B59)
                    drawRect(color, Offset(i * (segmentWidth + gap), 0f), Size(segmentWidth, size.height))
                }
            }
        }
    }
}

private fun DrawScope.drawPixel(x: Int, y: Int, width: Int, height: Int, color: Color) {
    drawRect(color, Offset(x.toFloat(), y.toFloat()), Size(width.toFloat(), height.toFloat()))
}

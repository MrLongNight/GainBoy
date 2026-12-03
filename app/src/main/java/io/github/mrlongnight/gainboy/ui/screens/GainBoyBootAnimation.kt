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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mrlongnight.gainboy.ui.theme.GainBoyColors
import io.github.mrlongnight.gainboy.ui.theme.isRetroGbc
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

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
            listOf(
                Color(0xFF35A853),
                Color(0xFFF3D23B),
                Color(0xFFF28C28),
                Color(0xFFE74747),
                Color(0xFF3977D5)
            )
        )
    }
    val backgroundColor = if (isRetroGbc()) {
        lerp(Color(0xFFD8D9D0), Color(0xFFF2F3EA), backgroundAlpha.value)
    } else {
        GainBoyColors.Background
    }

    LaunchedEffect(Unit) {
        backgroundAlpha.animateTo(1f, tween(GainBoyBootAnimationTiming.POWER_ON_MS.toInt()))
        coroutineScope {
            if (bootSoundEnabled) launch { onChime() }
            launch {
                ledAlpha.animateTo(1f, tween(90))
                delay(120)
                ledAlpha.animateTo(0.35f, tween(90))
            }
            launch {
                subtitleAlpha.animateTo(1f, tween(GainBoyBootAnimationTiming.SUBTITLE_MS.toInt()))
            }
            delay(GainBoyBootAnimationTiming.LOGO_START_OFFSET_MS)
            logoReveal.animateTo(1f, tween(GainBoyBootAnimationTiming.LOGO_REVEAL_MS.toInt()))
        }
        settledAlpha.animateTo(1f, tween(GainBoyBootAnimationTiming.SETTLE_MS.toInt()))
        delay(GainBoyBootAnimationTiming.HOLD_MS)
        logoScreenAlpha.animateTo(0f, tween(GainBoyBootAnimationTiming.EXIT_MS.toInt()))
        showGameIntro = true
        coroutineScope {
            if (bootSoundEnabled) launch { onGameIntroSound() }
            introProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(GainBoyBootAnimationTiming.GAME_INTRO_DURATION_MS.toInt())
            )
        }
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clickable(interactionSource = interactionSource, indication = null) {
                if (!finished) {
                    finished = true
                    onFinished()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (showGameIntro) {
            GameBoyGameIntro(progress = introProgress.value)
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = logoScreenAlpha.value },
                contentAlignment = Alignment.Center
            ) {
                val logoStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    fontSize = 48.sp,
                    letterSpacing = (-2).sp
                )
                Box(
                    modifier = Modifier
                        .clipToBounds()
                        .drawWithContent {
                            clipRect(right = size.width * logoReveal.value) {
                                this@drawWithContent.drawContent()
                            }
                        }
                ) {
                    Text("GAINBOY", style = logoStyle.copy(brush = rainbow))
                    Text(
                        "GAINBOY",
                        style = logoStyle.copy(color = Color(0xFF1E5BB8)),
                        modifier = Modifier.graphicsLayer { alpha = settledAlpha.value }
                    )
                }
                Text(
                    text = "SMART AUDIO BOOST",
                    color = Color(0xFF2B2B2B),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 2.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 112.dp)
                        .graphicsLayer { alpha = subtitleAlpha.value }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 30.dp, end = 30.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE53935))
                        .graphicsLayer { alpha = ledAlpha.value }
                )
            }
        }
    }
}

@Composable
private fun GameBoyGameIntro(progress: Float) {
    val fadeIn = (progress / 0.035f).coerceIn(0f, 1f)
    val fadeOut = ((1f - progress) / 0.045f).coerceIn(0f, 1f)
    val alpha = minOf(fadeIn, fadeOut)
    val blinkOn = (progress * 24f).toInt() % 2 == 0
    val accents = listOf(
        Color(0xFF42E2C2),
        Color(0xFFFF72AE),
        Color(0xFFFFD166),
        Color(0xFF75A7FF),
        Color(0xFFB99BFF)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(Color(0xFF10172E))
            .padding(18.dp)
            .border(4.dp, Color(0xFF42E2C2))
            .padding(5.dp)
            .border(2.dp, Color(0xFFFF72AE))
            .padding(5.dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF263D79), Color(0xFF17254D), Color(0xFF111C3C))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "GAINBOY",
                color = Color(0xFFFFFFFF),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = 34.sp,
                letterSpacing = 4.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = "COLOR AUDIO SYSTEM",
                color = accents[2],
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(3.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
            ) {
                val count = 25
                val slot = size.width / count
                val barWidth = slot * 0.62f
                for (index in 0 until count) {
                    val wave = (
                        (sin(progress.toDouble() * 2.0 * PI * 2.2 + index * 0.68) + 1.0) * 0.5
                    ).toFloat()
                    val steppedHeight = (0.18f + wave * 0.82f)
                        .let { (it * 7f).toInt() / 7f }
                    val barHeight = size.height * steppedHeight
                    drawRect(
                        color = accents[index % accents.size],
                        topLeft = Offset(index * slot + (slot - barWidth) / 2f, size.height - barHeight),
                        size = Size(barWidth, barHeight)
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "AUDIO ENGINE",
                        color = accents[0],
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        if (progress < 0.78f) "INITIALIZING" else "READY",
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                ) {
                    drawRect(color = Color(0xFF0B1530), size = size)
                    drawRect(
                        brush = Brush.horizontalGradient(accents),
                        size = Size(size.width * progress.coerceIn(0f, 1f), size.height)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (blinkOn) "SYSTEM READY" else " ",
                color = accents[1],
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 2.sp
            )
            Text(
                text = "TAP TO SKIP",
                color = accents[2],
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.sp
            )
        }
    }
}

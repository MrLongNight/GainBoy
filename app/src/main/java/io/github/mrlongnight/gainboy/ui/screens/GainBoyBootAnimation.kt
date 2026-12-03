package io.github.mrlongnight.gainboy.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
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
    const val TOTAL_DURATION_MS = 2_200L
}

@Composable
fun GainBoyBootAnimation(
    bootSoundEnabled: Boolean,
    onChime: suspend () -> Unit,
    onFinished: () -> Unit
) {
    val backgroundAlpha = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val logoReveal = remember { Animatable(0f) }
    val settledAlpha = remember { Animatable(0f) }
    val screenAlpha = remember { Animatable(1f) }
    val ledAlpha = remember { Animatable(0f) }
    val interactionSource = remember { MutableInteractionSource() }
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
        if (bootSoundEnabled) launch { onChime() }
        delay(GainBoyBootAnimationTiming.HOLD_MS)
        screenAlpha.animateTo(0f, tween(GainBoyBootAnimationTiming.EXIT_MS.toInt()))
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screenAlpha.value }
            .background(backgroundColor)
            .clickable(interactionSource = interactionSource, indication = null) {
                if (!finished) {
                    finished = true
                    onFinished()
                }
            },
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

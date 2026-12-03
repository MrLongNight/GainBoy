package io.github.mrlongnight.gainboy.ui.screens
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import kotlin.math.ceil
import kotlin.math.sqrt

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
    const val GAME_TITLE_APPEAR_MS = 3_600L
    const val GAME_TITLE_REVEAL_MS = 400L
    const val PIXEL_TRANSITION_START_MS = 5_300L
    const val PIXEL_TRANSITION_DURATION_MS = 1_200L
    const val TOTAL_DURATION_MS = LOGO_PHASE_DURATION_MS + GAME_INTRO_DURATION_MS
    fun titleRevealProgressAt(elapsedMs: Long): Float =
        ((elapsedMs - GAME_TITLE_APPEAR_MS).toFloat() / GAME_TITLE_REVEAL_MS)
            .coerceIn(0f, 1f)
    fun pixelTransitionProgressAt(elapsedMs: Long): Float =
        ((elapsedMs - PIXEL_TRANSITION_START_MS).toFloat() / PIXEL_TRANSITION_DURATION_MS)
            .coerceIn(0f, 1f)
}

internal fun pixelDissolveThreshold(
    row: Int,
    column: Int,
    rowCount: Int,
    columnCount: Int
): Float {
    val normalizedX = (column + 0.5f) / columnCount
    val normalizedY = (row + 0.5f) / rowCount
    val distanceFromCenter = sqrt(
        (normalizedX - 0.5f) * (normalizedX - 0.5f) +
            (normalizedY - 0.5f) * (normalizedY - 0.5f)
    ) / 0.7071068f
    val grain = ((row * 73 + column * 151 + row * column * 17) and 0xFF) / 255f
    return (distanceFromCenter * 0.68f + grain * 0.32f).coerceIn(0f, 1f)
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
            introProgress.animateTo(
                1f,
                tween(GainBoyBootAnimationTiming.GAME_INTRO_DURATION_MS.toInt(), easing = LinearEasing)
            )
        }
        if (!finished) {
            finished = true
            onFinished()
        }
    }
    Box(
        Modifier.fillMaxSize().clickable(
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
            Box(
                Modifier.fillMaxSize().background(backgroundColor)
                    .graphicsLayer { alpha = logoScreenAlpha.value },
                contentAlignment = Alignment.Center
            ) {
                val style = TextStyle(
                    fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic, fontSize = 48.sp, letterSpacing = (-2).sp
                )
                Box(Modifier.clipToBounds().drawWithContent {
                    clipRect(right = size.width * logoReveal.value) {
                        this@drawWithContent.drawContent()
                    }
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
    val elapsedMs = (progress.coerceIn(0f, 1f) *
        GainBoyBootAnimationTiming.GAME_INTRO_DURATION_MS).toLong()
    val titleReveal = GainBoyBootAnimationTiming.titleRevealProgressAt(elapsedMs)
    val transitionProgress = GainBoyBootAnimationTiming.pixelTransitionProgressAt(elapsedMs)
    val accent = Color(0xFF56E0B5)
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawPixelDissolve(transitionProgress)
            }
            .background(Color(0xFF10172E))
            .padding(horizontal = 18.dp, vertical = 28.dp)
            .border(4.dp, accent)
            .padding(5.dp)
            .border(2.dp, Color(0xFFF06B9A))
            .padding(6.dp)
            .background(Color(0xFF182B50)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                "OPEN AIR  /  FOREST STAGE",
                color = Color(0xFFFFD166),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 1.sp
            )
            Box(Modifier.fillMaxWidth().aspectRatio(1.48f)) {
                Canvas(Modifier.fillMaxSize().border(2.dp, Color(0xFF0A142A))) {
                    scale(size.width / 160f, size.height / 108f, pivot = Offset.Zero) {
                        drawPixel(0, 0, 160, 108, Color(0xFF1B2A50))
                        for (i in 0..15) {
                            val x = (i * 29 + 11) % 157
                            val y = (i * 17 + 5) % 43
                            val sparkle = if (i % 3 == 0) 2 else 1
                            drawPixel(x, y, sparkle, sparkle, Color(0xFFD9E9D1))
                        }
                        drawPixel(128, 10, 10, 2, Color(0xFFFFE6A6))
                        for (i in 0..8) {
                            drawPixel(10 + i * 18, 22 + (i % 3) * 2, 2, 2, Color(0xFFFFD166))
                        }
                        drawPixel(0, 57, 34, 15, Color(0xFF344A6E))
                        drawPixel(25, 50, 37, 22, Color(0xFF344A6E))
                        drawPixel(57, 55, 33, 17, Color(0xFF344A6E))
                        drawPixel(86, 49, 40, 23, Color(0xFF344A6E))
                        drawPixel(121, 55, 39, 17, Color(0xFF344A6E))
                        drawPixel(0, 68, 160, 40, Color(0xFF294B4B))
                        drawPixel(0, 79, 160, 29, Color(0xFF31583F))
                        drawPixel(0, 88, 160, 20, Color(0xFF244638))
                        drawPineTree(7, 82, Color(0xFF172F3A))
                        drawPineTree(22, 79, Color(0xFF1B3940))
                        drawPineTree(137, 81, Color(0xFF172F3A))
                        drawPineTree(153, 83, Color(0xFF1B3940))
                        val beat = (elapsedMs / 230L).toInt()
                        val beamLeft = if (beat % 2 == 0) Color(0x665AD6C2) else Color(0x66E65B9A)
                        val beamRight = if (beat % 2 == 0) Color(0x66E65B9A) else Color(0x665AD6C2)
                        drawPixel(61, 43, 3, 30, beamLeft)
                        drawPixel(96, 43, 3, 30, beamRight)
                        drawPixel(48, 47, 64, 5, Color(0xFF17223F))
                        drawPixel(53, 52, 54, 18, Color(0xFF35436D))
                        drawPixel(57, 55, 46, 11, Color(0xFF775078))
                        drawPixel(44, 61, 8, 20, Color(0xFF18233D))
                        drawPixel(108, 61, 8, 20, Color(0xFF18233D))
                        drawPixel(46, 64, 4, 5, Color(0xFF91A6A2))
                        drawPixel(110, 64, 4, 5, Color(0xFF91A6A2))
                        drawPixel(76, 51, 8, 4, Color(0xFF252941))
                        drawPixel(77, 54, 6, 6, Color(0xFFE6AD83))
                        drawPixel(76, 52, 8, 3, Color(0xFF20243C))
                        drawPixel(75, 60, 10, 9, Color(0xFF397EB0))
                        drawPixel(72, 62, 4, 6, Color(0xFFE6AD83))
                        drawPixel(84, 62, 4, 6, Color(0xFFE6AD83))
                        drawPixel(62, 69, 36, 8, Color(0xFF17243D))
                        drawPixel(64, 70, 32, 2, Color(0xFF91A6A2))
                        drawPixel(67, 72, 5, 3, Color(0xFF56E0B5))
                        drawPixel(77, 72, 5, 3, Color(0xFFFFD166))
                        drawPixel(87, 72, 5, 3, Color(0xFFF06B9A))
                        drawPixel(69, 67, 8, 2, Color(0xFF10172E))
                        drawRaveDancer(19, 101, Color(0xFFF06B9A), beat, 0)
                        drawRaveDancer(39, 103, Color(0xFFFFD166), beat, 1)
                        drawRaveDancer(121, 103, Color(0xFF56A7D8), beat, 2)
                        drawRaveDancer(142, 100, Color(0xFFB88BE8), beat, 3)
                    }
                }
                if (titleReveal > 0f) {
                    Column(
                        Modifier.align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .graphicsLayer {
                                alpha = titleReveal
                                scaleX = 0.96f + titleReveal * 0.04f
                                scaleY = 0.96f + titleReveal * 0.04f
                            }
                            .background(Color(0xEE192545))
                            .border(2.dp, Color(0xFFFFD166))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "GAINBOY",
                            color = Color(0xFFFFF1C7),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            letterSpacing = 3.sp
                        )
                        Text(
                            "OPEN AIR SOUND",
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }
            Text(
                "DJ SET  /  122 BPM  /  LIVE",
                color = Color(0xFFB7D9D5),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 1.sp
            )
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

private fun DrawScope.drawPixelDissolve(progress: Float) {
    if (progress <= 0f) return
    val tileSize = 20.dp.toPx()
    val columnCount = ceil(size.width / tileSize).toInt()
    val rowCount = ceil(size.height / tileSize).toInt()
    for (row in 0 until rowCount) {
        for (column in 0 until columnCount) {
            if (progress >= pixelDissolveThreshold(row, column, rowCount, columnCount)) {
                val left = column * tileSize
                val top = row * tileSize
                drawRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = Size(
                        minOf(tileSize, size.width - left),
                        minOf(tileSize, size.height - top)
                    ),
                    blendMode = BlendMode.Clear
                )
            }
        }
    }
}

private fun DrawScope.drawPineTree(centerX: Int, baseY: Int, color: Color) {
    drawPixel(centerX - 5, baseY - 15, 10, 4, color)
    drawPixel(centerX - 8, baseY - 11, 16, 5, color)
    drawPixel(centerX - 10, baseY - 6, 20, 6, color)
}

private fun DrawScope.drawRaveDancer(centerX: Int, floorY: Int, shirtColor: Color, beat: Int, phaseOffset: Int) {
    val dancing = (beat + phaseOffset) % 2 == 0
    val bounce = if (dancing) 0 else 2
    val headY = floorY - 16 + bounce
    drawPixel(centerX - 3, headY, 6, 6, Color(0xFFE6AD83))
    drawPixel(centerX - 4, headY - 2, 8, 3, Color(0xFF24263E))
    drawPixel(centerX - 4, floorY - 10 + bounce, 8, 8, shirtColor)
    drawPixel(centerX - 8, floorY - 18 + bounce, 3, 8, shirtColor)
    drawPixel(centerX - 9, floorY - 20 + bounce, 3, 3, Color(0xFFE6AD83))
    drawPixel(centerX + 5, floorY - 18 + bounce, 3, 8, shirtColor)
    drawPixel(centerX + 6, floorY - 21 + bounce, 3, 3, Color(0xFFE6AD83))
    drawPixel(centerX - 3, floorY - 2 + bounce, 2, 6, Color(0xFF252A42))
    drawPixel(centerX + 1, floorY - 2 + bounce, 2, 6, Color(0xFF252A42))
    drawPixel(centerX - 4, floorY + 3 + bounce, 4, 2, Color(0xFF111A2D))
    drawPixel(centerX + 1, floorY + 3 + bounce, 4, 2, Color(0xFF111A2D))
}

private fun DrawScope.drawPixel(x: Int, y: Int, width: Int, height: Int, color: Color) {
    drawRect(color, Offset(x.toFloat(), y.toFloat()), Size(width.toFloat(), height.toFloat()))
}

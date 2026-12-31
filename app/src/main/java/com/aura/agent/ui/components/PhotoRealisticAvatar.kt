package com.aura.agent.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aura.agent.R
import com.aura.agent.model.AgentState
import com.aura.agent.ui.theme.AuraColors
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private const val FRAME_IDLE = 0
private const val FRAME_BLINK = 1
private const val FRAME_HALF = 2
private const val FRAME_ROUND = 3
private const val FRAME_OPEN = 4

@Composable
fun PhotoRealisticAvatar(
    state: AgentState,
    audioLevel: Float,
    referencePhotoPath: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Pre-decode all 5 photorealistic pixel-matched lip-sync & blink frames for zero-flicker 60fps switching
    val builtInFrames = remember(context) {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
        listOf(
            R.drawable.veera_avatar_portrait,
            R.drawable.veera_frame_blink,
            R.drawable.veera_frame_mouth_half,
            R.drawable.veera_frame_mouth_round,
            R.drawable.veera_frame_mouth_open
        ).map { resId ->
            BitmapFactory.decodeResource(context.resources, resId, opts).asImageBitmap()
        }
    }

    val customBitmap = remember(referencePhotoPath) {
        if (!referencePhotoPath.isNullOrBlank()) {
            val f = File(referencePhotoPath)
            if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull() else null
        } else null
    }

    // Active lip-sync mouth frame (cycles smoothly through closed/half/round/open in sync with speaking!)
    var activeMouthFrame by remember { mutableIntStateOf(FRAME_IDLE) }
    var isBlinking by remember { mutableStateOf(false) }

    // Natural eye blinking cycle (runs in EVERY state!)
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2600L, 4800L))
            isBlinking = true
            delay(130L)
            isBlinking = false
            // Occasional double-blink like a real human
            if (Random.nextFloat() < 0.22f) {
                delay(140L)
                isBlinking = true
                delay(115L)
                isBlinking = false
            }
        }
    }

    // Real syllable lip-sync loop driven by SPEAKING state & audio amplitude
    LaunchedEffect(state) {
        if (state == AgentState.SPEAKING) {
            val patterns = listOf(
                listOf(FRAME_HALF, FRAME_OPEN, FRAME_ROUND, FRAME_HALF, FRAME_IDLE),
                listOf(FRAME_OPEN, FRAME_HALF, FRAME_OPEN, FRAME_ROUND, FRAME_IDLE),
                listOf(FRAME_ROUND, FRAME_OPEN, FRAME_HALF, FRAME_ROUND, FRAME_HALF)
            )
            var step = 0
            while (true) {
                val pattern = patterns[(step / 5) % patterns.size]
                val nextFrame = pattern[step % pattern.size]
                // Respond dynamically to real audio level too
                activeMouthFrame = when {
                    audioLevel < 0.14f -> FRAME_IDLE
                    audioLevel > 0.72f -> FRAME_OPEN
                    else -> nextFrame
                }
                step++
                delay(Random.nextLong(75L, 125L))
            }
        } else {
            activeMouthFrame = FRAME_IDLE
        }
    }

    val displayedFrameIndex = when {
        state != AgentState.SPEAKING && isBlinking -> FRAME_BLINK
        state == AgentState.SPEAKING && isBlinking && activeMouthFrame == FRAME_IDLE -> FRAME_BLINK
        else -> activeMouthFrame
    }

    val rimTarget = when (state) {
        AgentState.IDLE -> AuraColors.HologramCyan
        AgentState.LISTENING -> AuraColors.NeonEmerald
        AgentState.THINKING -> AuraColors.ThinkViolet
        AgentState.SEARCHING -> AuraColors.ElectricBlue
        AgentState.SPEAKING -> AuraColors.HologramBright
        AgentState.EXECUTING -> AuraColors.ActionAmber
        AgentState.AWAITING_APPROVAL -> AuraColors.ActionAmber
        AgentState.ERROR -> AuraColors.AlertCoral
    }
    val rimColor by animateColorAsState(rimTarget, tween(420), label = "rimColor")

    val loop = rememberInfiniteTransition(label = "photoMotion")
    val breath by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val headTilt by loop.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(if (state == AgentState.SPEAKING) 2000 else 5800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "headTilt"
    )
    val driftX by loop.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(6400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "driftX"
    )
    val wavePhase by loop.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "wavePhase"
    )

    val lvl = audioLevel.coerceIn(0f, 1f)
    val speakBounce = if (state == AgentState.SPEAKING) lvl * 4f else 0f
    val dynamicScale = 1.03f + breath * 0.015f + (if (state == AgentState.SPEAKING) lvl * 0.012f else 0f)
    val dynamicTilt = when (state) {
        AgentState.SPEAKING -> headTilt * (0.75f + lvl * 0.65f)
        AgentState.LISTENING -> headTilt * 0.45f - 0.5f
        AgentState.THINKING -> headTilt * 0.35f + 0.8f
        else -> headTilt * 0.25f
    }

    Box(modifier = modifier.fillMaxSize()) {
        val imageModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = dynamicScale
                scaleY = dynamicScale
                translationY = -breath * 5f - speakBounce
                translationX = driftX * (if (state == AgentState.SPEAKING) 1.1f else 0.55f)
                rotationZ = dynamicTilt
            }

        Image(
            bitmap = customBitmap ?: builtInFrames[displayedFrameIndex],
            contentDescription = "VEERA animated talking avatar",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = imageModifier
        )

        // Clean studio edge vignette
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x9A030712),
                        0.16f to Color.Transparent,
                        0.66f to Color.Transparent,
                        0.84f to Color(0xCC040914),
                        1.0f to Color(0xF502050C)
                    )
                )
        )

        // Subtle rim-light aura synced to mood/state
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            rimColor.copy(alpha = if (state == AgentState.SPEAKING || state == AgentState.LISTENING) 0.14f + lvl * 0.16f else 0.07f)
                        ),
                        radius = 1200f
                    )
                )
        )

        // Subtle voice level strip below shoulders
        if (state == AgentState.SPEAKING || state == AgentState.LISTENING || state == AgentState.THINKING || state == AgentState.SEARCHING) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 186.dp, start = 96.dp, end = 96.dp)
                    .height(24.dp)
            ) {
                val count = 19
                val gap = size.width / (count - 1)
                val energy = when (state) {
                    AgentState.SPEAKING -> maxOf(0.35f, lvl)
                    AgentState.LISTENING -> maxOf(0.22f, lvl)
                    else -> 0.18f
                }
                for (i in 0 until count) {
                    val norm = abs(i - (count - 1) * 0.5f) / ((count - 1) * 0.5f)
                    val envelope = (1f - norm * norm).coerceAtLeast(0.15f)
                    val wave = abs(sin(wavePhase * 2.8f + i * 0.65f))
                    val barH = 3.dp.toPx() + energy * 18.dp.toPx() * envelope * (0.4f + 0.6f * wave)
                    drawRoundRect(
                        color = rimColor.copy(alpha = 0.85f),
                        topLeft = Offset(i * gap - 1.5.dp.toPx(), size.height * 0.5f - barH * 0.5f),
                        size = Size(3.dp.toPx(), barH),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
            }
        }
    }
}

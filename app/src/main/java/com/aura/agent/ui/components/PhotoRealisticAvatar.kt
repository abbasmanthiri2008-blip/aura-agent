package com.aura.agent.ui.components

import android.graphics.Bitmap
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
import com.aura.agent.model.AvatarEmotion
import com.aura.agent.ui.theme.AuraColors
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private const val F_IDLE = 0
private const val F_BLINK = 1
private const val F_HALF = 2
private const val F_ROUND = 3
private const val F_OPEN = 4
private const val F_HAPPY = 5
private const val F_LAUGH = 6
private const val F_THINKING = 7
private const val F_SURPRISED = 8
private const val F_SERIOUS = 9

@Composable
fun PhotoRealisticAvatar(
    state: AgentState,
    emotion: AvatarEmotion,
    audioLevel: Float,
    referencePhotoPath: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Pre-decode all 10 pixel-matched photorealistic emotion + lip-sync + blink frames
    val frames = remember(context) {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        listOf(
            R.drawable.veera_avatar_portrait,
            R.drawable.veera_frame_blink,
            R.drawable.veera_frame_mouth_half,
            R.drawable.veera_frame_mouth_round,
            R.drawable.veera_frame_mouth_open,
            R.drawable.veera_emo_happy,
            R.drawable.veera_emo_laugh,
            R.drawable.veera_emo_thinking,
            R.drawable.veera_emo_surprised,
            R.drawable.veera_emo_serious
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

    var mouthFrame by remember { mutableIntStateOf(F_IDLE) }
    var isBlinking by remember { mutableStateOf(false) }

    // Natural human blinking (with occasional double-blink)
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2500L, 4600L))
            isBlinking = true
            delay(130L)
            isBlinking = false
            if (Random.nextFloat() < 0.25f) {
                delay(140L)
                isBlinking = true
                delay(115L)
                isBlinking = false
            }
        }
    }

    // Real expressive lip-sync loop blended with current emotion!
    LaunchedEffect(state, emotion) {
        if (state == AgentState.SPEAKING) {
            val emoAnchor = when (emotion) {
                AvatarEmotion.HAPPY -> F_HAPPY
                AvatarEmotion.LAUGHING -> F_LAUGH
                AvatarEmotion.SURPRISED -> F_SURPRISED
                AvatarEmotion.SERIOUS -> F_SERIOUS
                AvatarEmotion.THINKING -> F_THINKING
                AvatarEmotion.NEUTRAL -> F_IDLE
            }
            val patterns = listOf(
                listOf(F_HALF, F_OPEN, F_ROUND, emoAnchor, F_HALF),
                listOf(F_OPEN, F_HALF, F_OPEN, F_ROUND, emoAnchor),
                listOf(emoAnchor, F_HALF, F_ROUND, F_OPEN, F_HALF)
            )
            var idx = 0
            while (true) {
                val pattern = patterns[(idx / 5) % patterns.size]
                val candidate = pattern[idx % pattern.size]
                mouthFrame = when {
                    audioLevel < 0.14f -> emoAnchor
                    audioLevel > 0.72f -> if (emotion == AvatarEmotion.LAUGHING) F_LAUGH else F_OPEN
                    else -> candidate
                }
                idx++
                delay(Random.nextLong(80L, 130L))
            }
        } else {
            mouthFrame = when {
                state == AgentState.THINKING || state == AgentState.SEARCHING -> F_THINKING
                state == AgentState.AWAITING_APPROVAL || state == AgentState.ERROR -> F_SERIOUS
                else -> when (emotion) {
                    AvatarEmotion.HAPPY -> F_HAPPY
                    AvatarEmotion.LAUGHING -> F_LAUGH
                    AvatarEmotion.THINKING -> F_THINKING
                    AvatarEmotion.SURPRISED -> F_SURPRISED
                    AvatarEmotion.SERIOUS -> F_SERIOUS
                    AvatarEmotion.NEUTRAL -> F_IDLE
                }
            }
        }
    }

    val activeFrameIndex = when {
        isBlinking && state != AgentState.SPEAKING && emotion == AvatarEmotion.NEUTRAL -> F_BLINK
        isBlinking && state == AgentState.LISTENING -> F_BLINK
        isBlinking && mouthFrame == F_IDLE -> F_BLINK
        else -> mouthFrame
    }

    val rimTarget = when (state) {
        AgentState.IDLE -> when (emotion) {
            AvatarEmotion.HAPPY, AvatarEmotion.LAUGHING -> AuraColors.NeonEmerald
            AvatarEmotion.SURPRISED -> AuraColors.ActionAmber
            AvatarEmotion.SERIOUS -> AuraColors.AlertCoral
            AvatarEmotion.THINKING -> AuraColors.ThinkViolet
            AvatarEmotion.NEUTRAL -> AuraColors.HologramCyan
        }
        AgentState.LISTENING -> AuraColors.NeonEmerald
        AgentState.THINKING -> AuraColors.ThinkViolet
        AgentState.SEARCHING -> AuraColors.ElectricBlue
        AgentState.SPEAKING -> AuraColors.HologramBright
        AgentState.EXECUTING, AgentState.AWAITING_APPROVAL -> AuraColors.ActionAmber
        AgentState.ERROR -> AuraColors.AlertCoral
    }
    val rimColor by animateColorAsState(rimTarget, tween(400), label = "rimColor")

    val loop = rememberInfiniteTransition(label = "emoMotion")
    val breath by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val nodTilt by loop.animateFloat(-1.3f, 1.3f, infiniteRepeatable(tween(if (state == AgentState.SPEAKING) 1900 else 5600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "nodTilt")
    val driftX by loop.animateFloat(-5f, 5f, infiniteRepeatable(tween(6400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "driftX")
    val wavePhase by loop.animateFloat(0f, (2.0 * PI).toFloat(), infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "wavePhase")

    val lvl = audioLevel.coerceIn(0f, 1f)
    val emotionBounce = when {
        state == AgentState.SPEAKING -> lvl * 4.5f
        emotion == AvatarEmotion.LAUGHING -> breath * 6f
        else -> 0f
    }
    val dynamicScale = 1.03f + breath * 0.015f + (if (state == AgentState.SPEAKING) lvl * 0.014f else 0f)
    val dynamicTilt = when {
        state == AgentState.SPEAKING -> nodTilt * (0.85f + lvl * 0.65f)
        emotion == AvatarEmotion.THINKING || state == AgentState.THINKING -> 1.4f + nodTilt * 0.35f
        emotion == AvatarEmotion.SURPRISED -> -0.6f
        state == AgentState.LISTENING -> -0.7f + nodTilt * 0.4f
        else -> nodTilt * 0.25f
    }

    Box(modifier = modifier.fillMaxSize()) {
        Image(
            bitmap = customBitmap ?: frames[activeFrameIndex],
            contentDescription = "VEERA expressive avatar",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = dynamicScale
                    scaleY = dynamicScale
                    translationY = -breath * 5f - emotionBounce
                    translationX = driftX * (if (state == AgentState.SPEAKING) 1.15f else 0.55f)
                    rotationZ = dynamicTilt
                }
        )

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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            rimColor.copy(alpha = if (state == AgentState.SPEAKING || state == AgentState.LISTENING) 0.15f + lvl * 0.16f else 0.08f)
                        ),
                        radius = 1200f
                    )
                )
        )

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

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aura.agent.R
import com.aura.agent.model.AgentState
import com.aura.agent.ui.theme.AuraColors
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun PhotoRealisticAvatar(
    state: AgentState,
    audioLevel: Float,
    referencePhotoPath: String?,
    modifier: Modifier = Modifier
) {
    val customBitmap = remember(referencePhotoPath) {
        if (!referencePhotoPath.isNullOrBlank()) {
            val f = File(referencePhotoPath)
            if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull() else null
        } else null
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
    val rimColor by animateColorAsState(rimTarget, tween(450), label = "rimColor")

    val loop = rememberInfiniteTransition(label = "photoAvatar")
    val breath by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val headTilt by loop.animateFloat(
        initialValue = -1.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(if (state == AgentState.SPEAKING) 2100 else 5600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "headTilt"
    )
    val driftX by loop.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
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
    val speakBounce = if (state == AgentState.SPEAKING) lvl * 5.5f else 0f
    val dynamicScale = 1.035f + breath * 0.018f + (if (state == AgentState.SPEAKING) lvl * 0.022f else 0f)
    val dynamicTilt = when (state) {
        AgentState.SPEAKING -> headTilt * (0.85f + lvl * 0.9f)
        AgentState.LISTENING -> headTilt * 0.55f - 0.6f
        AgentState.THINKING -> headTilt * 0.4f + 0.8f
        else -> headTilt * 0.3f
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-screen medium close-up photorealistic human portrait with smooth 2.5D breathing, nod & lip-sync cadence
        val imageModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = dynamicScale
                scaleY = dynamicScale + (if (state == AgentState.SPEAKING) lvl * 0.012f else 0f)
                translationY = -breath * 6f - speakBounce
                translationX = driftX * (if (state == AgentState.SPEAKING) 1.3f else 0.7f)
                rotationZ = dynamicTilt
            }

        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = "VEERA photo-realistic avatar",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = imageModifier
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.veera_avatar_portrait),
                contentDescription = "VEERA studio portrait avatar",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = imageModifier
            )
        }

        // Subtle studio key-light & state rim vignette (keeps face 100% natural, never cartoonish!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xAA030712),
                        0.18f to Color.Transparent,
                        0.62f to Color.Transparent,
                        0.82f to Color(0xCC040914),
                        1.0f to Color(0xF502050C)
                    )
                )
        )

        // Subtle dynamic rim light pulse reacting to voice / state
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            rimColor.copy(alpha = if (state == AgentState.SPEAKING || state == AgentState.LISTENING) 0.16f + lvl * 0.18f else 0.08f)
                        ),
                        radius = 1200f
                    )
                )
        )

        // Clean voice-synced audio spectrum strip along the lower chest area (keeps face completely unobstructed!)
        if (state == AgentState.SPEAKING || state == AgentState.LISTENING || state == AgentState.THINKING || state == AgentState.SEARCHING) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 198.dp, start = 96.dp, end = 96.dp)
                    .height(28.dp)
            ) {
                val count = 19
                val gap = size.width / (count - 1)
                val energy = when (state) {
                    AgentState.SPEAKING -> maxOf(0.32f, lvl)
                    AgentState.LISTENING -> maxOf(0.22f, lvl)
                    else -> 0.18f
                }
                for (i in 0 until count) {
                    val norm = abs(i - (count - 1) * 0.5f) / ((count - 1) * 0.5f)
                    val envelope = (1f - norm * norm).coerceAtLeast(0.15f)
                    val wave = abs(sin(wavePhase * 2.8f + i * 0.65f))
                    val barH = 3.dp.toPx() + energy * 22.dp.toPx() * envelope * (0.4f + 0.6f * wave)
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

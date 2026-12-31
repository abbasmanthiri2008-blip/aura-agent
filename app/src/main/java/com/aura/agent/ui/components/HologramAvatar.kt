package com.aura.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aura.agent.model.AgentState
import com.aura.agent.ui.theme.AuraColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun HologramAvatar(
    state: AgentState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 250.dp
) {
    val palette = when (state) {
        AgentState.IDLE -> AuraColors.HologramCyan to AuraColors.ElectricBlue
        AgentState.LISTENING -> AuraColors.NeonEmerald to AuraColors.HologramCyan
        AgentState.THINKING -> AuraColors.ThinkViolet to AuraColors.DeepViolet
        AgentState.SEARCHING -> AuraColors.ElectricBlue to AuraColors.HologramCyan
        AgentState.SPEAKING -> AuraColors.HologramBright to AuraColors.ElectricBlue
        AgentState.EXECUTING -> AuraColors.ActionAmber to AuraColors.HologramCyan
        AgentState.AWAITING_APPROVAL -> AuraColors.ActionAmber to AuraColors.HologramBright
        AgentState.ERROR -> AuraColors.AlertCoral to Color(0xFFFF8A80)
    }

    val mainHue by animateColorAsState(palette.first, tween(380), label = "mainHue")
    val subHue by animateColorAsState(palette.second, tween(380), label = "subHue")

    val loop = rememberInfiniteTransition(label = "avatarLoop")
    val cwAngle by loop.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (state == AgentState.THINKING) 5200 else 16000, easing = LinearEasing)),
        label = "cwAngle"
    )
    val ccwAngle by loop.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(if (state == AgentState.THINKING) 3400 else 11000, easing = LinearEasing)),
        label = "ccwAngle"
    )
    val pulse by loop.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val sweep by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (state == AgentState.THINKING) 1300 else 3200, easing = LinearEasing)),
        label = "sweep"
    )
    val phase by loop.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "phase"
    )

    var eyelid by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2600L, 5000L))
            listOf(0.55f, 0.12f, 0.42f, 0.85f, 1f).forEach { factor ->
                eyelid = factor
                delay(32L)
            }
        }
    }

    val level = audioLevel.coerceIn(0f, 1f)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val mid = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val rad = minOf(this.size.width, this.size.height) * 0.44f

            drawAuraBackdrop(mid, rad, pulse, level, mainHue, subHue, state)
            drawOrbitalRings(mid, rad, cwAngle, ccwAngle, phase, level, mainHue, subHue, state)
            drawFaceCore(mid, rad * 0.72f, sweep, phase, eyelid, level, mainHue, subHue, state)
        }
    }
}

private fun DrawScope.drawAuraBackdrop(
    mid: Offset,
    rad: Float,
    pulse: Float,
    level: Float,
    mainHue: Color,
    subHue: Color,
    state: AgentState
) {
    val haloRadius = rad * (pulse + level * 0.1f) * 1.24f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                mainHue.copy(alpha = 0.25f + level * 0.22f),
                subHue.copy(alpha = 0.12f),
                Color.Transparent
            ),
            center = mid,
            radius = haloRadius
        ),
        radius = haloRadius,
        center = mid
    )
    if (state == AgentState.SPEAKING || state == AgentState.LISTENING || state == AgentState.EXECUTING) {
        drawCircle(
            color = mainHue.copy(alpha = 0.25f + level * 0.35f),
            radius = rad * (0.95f + level * 0.16f),
            center = mid,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

private fun DrawScope.drawOrbitalRings(
    mid: Offset,
    rad: Float,
    cwAngle: Float,
    ccwAngle: Float,
    phase: Float,
    level: Float,
    mainHue: Color,
    subHue: Color,
    state: AgentState
) {
    rotate(degrees = cwAngle, pivot = mid) {
        val outerR = rad * 0.96f
        val rectTop = Offset(mid.x - outerR, mid.y - outerR)
        val rectSize = Size(outerR * 2f, outerR * 2f)
        listOf(10f to 52f, 88f to 44f, 160f to 62f, 248f to 48f, 318f to 28f).forEach { (start, span) ->
            drawArc(
                color = mainHue.copy(alpha = 0.78f),
                startAngle = start,
                sweepAngle = span,
                useCenter = false,
                topLeft = rectTop,
                size = rectSize,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }

    val spokes = 44
    for (idx in 0 until spokes) {
        val theta = (idx * 2.0 * PI / spokes).toFloat()
        val boost = when (state) {
            AgentState.SPEAKING, AgentState.LISTENING -> 0.03f + level * 0.14f * (0.35f + 0.65f * abs(sin(theta * 5f + phase * 2f)))
            AgentState.THINKING -> 0.03f + 0.06f * abs(sin(theta * 3f + phase * 2.4f))
            AgentState.EXECUTING -> 0.04f + 0.05f * abs(cos(theta * 4f - phase * 2f))
            else -> 0.02f + 0.015f * abs(sin(theta * 3f + phase))
        }
        val r0 = rad * 0.84f
        val r1 = rad * (0.87f + boost)
        drawLine(
            color = if (idx % 4 == 0) mainHue.copy(alpha = 0.84f) else subHue.copy(alpha = 0.42f),
            start = Offset(mid.x + cos(theta) * r0, mid.y + sin(theta) * r0),
            end = Offset(mid.x + cos(theta) * r1, mid.y + sin(theta) * r1),
            strokeWidth = if (idx % 4 == 0) 2.dp.toPx() else 1.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    rotate(degrees = ccwAngle, pivot = mid) {
        drawCircle(
            color = subHue.copy(alpha = 0.45f),
            radius = rad * 0.77f,
            center = mid,
            style = Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
            )
        )
    }
}

private fun DrawScope.drawFaceCore(
    mid: Offset,
    r: Float,
    sweep: Float,
    phase: Float,
    eyelid: Float,
    level: Float,
    mainHue: Color,
    subHue: Color,
    state: AgentState
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF0C2545), Color(0xFF051126), Color(0xFF030812)),
            center = Offset(mid.x, mid.y - r * 0.1f),
            radius = r * 1.04f
        ),
        radius = r * 1.02f,
        center = mid
    )

    val silhouette = Path().apply {
        moveTo(mid.x, mid.y - r * 0.76f)
        cubicTo(mid.x + r * 0.6f, mid.y - r * 0.76f, mid.x + r * 0.7f, mid.y - r * 0.2f, mid.x + r * 0.63f, mid.y + r * 0.18f)
        cubicTo(mid.x + r * 0.56f, mid.y + r * 0.5f, mid.x + r * 0.28f, mid.y + r * 0.76f, mid.x, mid.y + r * 0.8f)
        cubicTo(mid.x - r * 0.28f, mid.y + r * 0.76f, mid.x - r * 0.56f, mid.y + r * 0.5f, mid.x - r * 0.63f, mid.y + r * 0.18f)
        cubicTo(mid.x - r * 0.7f, mid.y - r * 0.2f, mid.x - r * 0.6f, mid.y - r * 0.76f, mid.x, mid.y - r * 0.76f)
        close()
    }
    drawPath(silhouette, mainHue.copy(alpha = 0.08f))
    drawPath(silhouette, mainHue.copy(alpha = 0.56f), style = Stroke(width = 1.6.dp.toPx()))

    val scanY = mid.y - r * 0.65f + sweep * (r * 1.3f)
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, mainHue.copy(alpha = if (state == AgentState.THINKING) 0.52f else 0.2f), Color.Transparent),
            startX = mid.x - r * 0.6f,
            endX = mid.x + r * 0.6f
        ),
        start = Offset(mid.x - r * 0.6f, scanY),
        end = Offset(mid.x + r * 0.6f, scanY),
        strokeWidth = 2.dp.toPx()
    )

    val foreheadY = mid.y - r * 0.48f
    drawCircle(color = mainHue.copy(alpha = 0.72f), radius = r * 0.045f, center = Offset(mid.x, foreheadY))

    val eyeScale = when (state) {
        AgentState.THINKING -> 0.58f * eyelid
        AgentState.LISTENING -> 1.1f * eyelid
        AgentState.SPEAKING -> (0.94f + level * 0.14f) * eyelid
        else -> eyelid
    }
    val lookX = sin(phase * 0.55f) * (if (state == AgentState.THINKING) r * 0.06f else r * 0.02f)
    val lookY = if (state == AgentState.THINKING) -r * 0.02f else cos(phase * 0.4f) * r * 0.01f

    listOf(-1f, 1f).forEach { dir ->
        val ex = mid.x + dir * r * 0.28f
        val ey = mid.y - r * 0.1f
        val w = r * 0.25f
        val h = maxOf(r * 0.135f * eyeScale, 2.dp.toPx())
        val eyeShape = Path().apply {
            moveTo(ex - w * 0.5f, ey)
            quadraticTo(ex, ey - h * 1.1f, ex + w * 0.5f, ey)
            quadraticTo(ex, ey + h * 1.1f, ex - w * 0.5f, ey)
            close()
        }
        drawCircle(
            brush = Brush.radialGradient(listOf(mainHue.copy(alpha = 0.42f), Color.Transparent), Offset(ex, ey), w * 0.8f),
            radius = w * 0.8f,
            center = Offset(ex, ey)
        )
        drawPath(eyeShape, mainHue.copy(alpha = 0.22f))
        drawPath(eyeShape, mainHue.copy(alpha = 0.92f), style = Stroke(width = 1.8.dp.toPx()))
        if (h > 4.dp.toPx()) {
            val ir = minOf(w * 0.24f, h * 0.65f)
            val pMid = Offset(ex + lookX, ey + lookY)
            drawCircle(subHue.copy(alpha = 0.85f), ir, pMid)
            drawCircle(Color.White.copy(alpha = 0.95f), ir * 0.5f, pMid)
        }
        val browY = ey - r * 0.16f + when (state) {
            AgentState.LISTENING -> -r * 0.03f
            AgentState.THINKING -> r * 0.02f
            else -> 0f
        }
        drawLine(
            color = mainHue.copy(alpha = 0.68f),
            start = Offset(ex - dir * w * 0.45f, browY + if (state == AgentState.THINKING) r * 0.02f else 0f),
            end = Offset(ex + dir * w * 0.48f, browY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    drawLine(
        color = mainHue.copy(alpha = 0.35f),
        start = Offset(mid.x, mid.y - r * 0.04f),
        end = Offset(mid.x, mid.y + r * 0.15f),
        strokeWidth = 1.4.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Voice-reactive holographic lip-sync bars
    val mouthCenter = Offset(mid.x, mid.y + r * 0.32f)
    val mouthW = r * 0.54f
    val bars = 11
    val stepX = mouthW / (bars - 1)
    val leftX = mouthCenter.x - mouthW * 0.5f
    val energy = when (state) {
        AgentState.SPEAKING -> maxOf(0.3f, level)
        AgentState.LISTENING -> maxOf(0.18f, level)
        AgentState.EXECUTING -> 0.24f
        AgentState.THINKING -> 0.14f
        else -> 0.04f
    }

    if (state == AgentState.IDLE || state == AgentState.ERROR) {
        val smile = Path().apply {
            moveTo(leftX, mouthCenter.y - 2.dp.toPx())
            quadraticTo(mouthCenter.x, mouthCenter.y + 10.dp.toPx(), leftX + mouthW, mouthCenter.y - 2.dp.toPx())
        }
        drawPath(smile, mainHue.copy(alpha = 0.72f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
    } else {
        for (i in 0 until bars) {
            val x = leftX + i * stepX
            val norm = abs(i - (bars - 1) * 0.5f) / ((bars - 1) * 0.5f)
            val arch = (1f - norm * norm).coerceAtLeast(0.18f)
            val flutter = abs(sin(phase * 2.9f + i * 0.72f))
            val barH = 3.dp.toPx() + energy * 28.dp.toPx() * arch * (0.4f + 0.6f * flutter)
            drawRoundRect(
                color = if (i % 2 == 0) mainHue.copy(alpha = 0.92f) else subHue.copy(alpha = 0.82f),
                topLeft = Offset(x - 1.8.dp.toPx(), mouthCenter.y - barH * 0.5f),
                size = Size(3.6.dp.toPx(), barH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}

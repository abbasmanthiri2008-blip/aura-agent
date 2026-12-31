package com.aura.agent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AuraColors {
    val DeepSpace = Color(0xFF03060F)
    val ObsidianSurface = Color(0xFF080E1D)
    val GlassSurface = Color(0xCC0D172B)
    val CardSurface = Color(0xFF0D172B)
    val CardElevated = Color(0xFF13223D)
    val CardBorder = Color(0xFF213C66)
    val GlassBorder = Color(0x3884FFFF)

    val HologramCyan = Color(0xFF00E5FF)
    val HologramBright = Color(0xFF9EFFFF)
    val ElectricBlue = Color(0xFF3D7BFF)
    val NeonEmerald = Color(0xFF00E676)
    val CallGreen = Color(0xFF00C853)
    val EndCallRed = Color(0xFFFF3B5C)
    val ThinkViolet = Color(0xFFB388FF)
    val DeepViolet = Color(0xFF651FFF)
    val ActionAmber = Color(0xFFFFCA28)
    val AlertCoral = Color(0xFFFF5252)

    val TextPrimary = Color(0xFFF0F7FF)
    val TextSecondary = Color(0xFF9BB2D1)
    val TextMuted = Color(0xFF607B9E)
}

private val VeeraColorScheme = darkColorScheme(
    primary = AuraColors.HologramCyan,
    onPrimary = Color(0xFF02101A),
    secondary = AuraColors.ElectricBlue,
    onSecondary = Color.White,
    tertiary = AuraColors.ThinkViolet,
    background = AuraColors.DeepSpace,
    onBackground = AuraColors.TextPrimary,
    surface = AuraColors.ObsidianSurface,
    onSurface = AuraColors.TextPrimary,
    surfaceVariant = AuraColors.CardSurface,
    onSurfaceVariant = AuraColors.TextSecondary,
    error = AuraColors.AlertCoral
)

private val VeeraTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = 2.4.sp,
        color = AuraColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.4.sp,
        color = AuraColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = AuraColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 1.1.sp,
        color = AuraColors.TextSecondary
    )
)

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VeeraColorScheme,
        typography = VeeraTypography,
        content = content
    )
}

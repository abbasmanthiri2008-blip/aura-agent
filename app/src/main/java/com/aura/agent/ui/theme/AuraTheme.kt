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
    val DeepSpace = Color(0xFF040914)
    val SpaceSurface = Color(0xFF0A1426)
    val CardSurface = Color(0xFF0E1B33)
    val CardBorder = Color(0xFF1E3A5F)

    val HologramCyan = Color(0xFF00E5FF)
    val HologramBright = Color(0xFF84FFFF)
    val ElectricBlue = Color(0xFF2979FF)
    val NeonEmerald = Color(0xFF00E676)
    val ThinkViolet = Color(0xFFB388FF)
    val DeepViolet = Color(0xFF651FFF)
    val ActionAmber = Color(0xFFFFCA28)
    val AlertCoral = Color(0xFFFF5252)

    val TextPrimary = Color(0xFFEAF6FF)
    val TextSecondary = Color(0xFF8FA8C8)
    val TextMuted = Color(0xFF567093)
}

private val AuraColorScheme = darkColorScheme(
    primary = AuraColors.HologramCyan,
    onPrimary = Color(0xFF02101A),
    secondary = AuraColors.ElectricBlue,
    onSecondary = Color.White,
    tertiary = AuraColors.ThinkViolet,
    background = AuraColors.DeepSpace,
    onBackground = AuraColors.TextPrimary,
    surface = AuraColors.SpaceSurface,
    onSurface = AuraColors.TextPrimary,
    surfaceVariant = AuraColors.CardSurface,
    onSurfaceVariant = AuraColors.TextSecondary,
    error = AuraColors.AlertCoral
)

private val AuraTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = 2.sp,
        color = AuraColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.5.sp,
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
        fontSize = 11.sp,
        letterSpacing = 1.sp,
        color = AuraColors.TextSecondary
    )
)

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AuraColorScheme,
        typography = AuraTypography,
        content = content
    )
}

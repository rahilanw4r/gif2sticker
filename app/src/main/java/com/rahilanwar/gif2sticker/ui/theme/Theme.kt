package com.rahilanwar.gif2sticker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Refined dark editorial studio palette: warm obsidian canvas, crisp hairline
 * borders, high-contrast alabaster controls, and restrained botanical emerald
 * solely for ready/WhatsApp/success states.
 */
object StudioColors {
    val Canvas = Color(0xFF0C0D0F)
    val Surface = Color(0xFF14161A)
    val SurfaceRaised = Color(0xFF1C2026)
    val SurfaceHover = Color(0xFF232830)
    val Border = Color(0xFF252A33)
    val BorderSubtle = Color(0xFF1D2128)

    val Ink = Color(0xFFF2F4F7)
    val InkSecondary = Color(0xFF9AA2AE)
    val InkMuted = Color(0xFF666F7C)

    val Primary = Color(0xFFF2F4F7)
    val OnPrimary = Color(0xFF0C0D0F)

    val Emerald = Color(0xFF32C978)
    val EmeraldMuted = Color(0xFF13291E)
    val OnEmerald = Color(0xFF051C10)

    val Amber = Color(0xFFE9B44C)
    val AmberSurface = Color(0xFF262013)

    val Danger = Color(0xFFFF6B6B)
    val DangerSurface = Color(0xFF2A1719)

    val CheckerDarkA = Color(0xFF171A1F)
    val CheckerDarkB = Color(0xFF20242B)
    val CheckerLightA = Color(0xFFE9ECEF)
    val CheckerLightB = Color(0xFFD7DCE2)
}

private val StudioColorScheme = darkColorScheme(
    primary = StudioColors.Primary,
    onPrimary = StudioColors.OnPrimary,
    primaryContainer = StudioColors.SurfaceRaised,
    onPrimaryContainer = StudioColors.Ink,
    secondary = StudioColors.Emerald,
    onSecondary = StudioColors.OnEmerald,
    secondaryContainer = StudioColors.EmeraldMuted,
    onSecondaryContainer = StudioColors.Emerald,
    background = StudioColors.Canvas,
    onBackground = StudioColors.Ink,
    surface = StudioColors.Surface,
    onSurface = StudioColors.Ink,
    surfaceVariant = StudioColors.SurfaceRaised,
    onSurfaceVariant = StudioColors.InkSecondary,
    outline = StudioColors.Border,
    outlineVariant = StudioColors.BorderSubtle,
    error = StudioColors.Danger,
    onError = Color(0xFF28080A),
    errorContainer = StudioColors.DangerSurface,
    onErrorContainer = StudioColors.Danger
)

private val StudioTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp
    )
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun Gif2StickerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}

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
 * Refined dark graphite palette: calm low-noise surfaces, clean alabaster
 * typography, minimal hairlines, and botanical emerald strictly for WhatsApp
 * and active states.
 */
object StudioColors {
    val Canvas = Color(0xFF0B0C0E)
    val Surface = Color(0xFF131518)
    val SurfaceRaised = Color(0xFF1B1E23)
    val SurfaceHover = Color(0xFF23272E)
    val Border = Color(0xFF242830)
    val BorderSubtle = Color(0xFF1B1E24)

    val Ink = Color(0xFFF3F4F6)
    val InkSecondary = Color(0xFF9EA5B0)
    val InkMuted = Color(0xFF6B7280)

    val Primary = Color(0xFFF3F4F6)
    val OnPrimary = Color(0xFF0B0C0E)

    val Emerald = Color(0xFF2EC971)
    val EmeraldMuted = Color(0xFF10261A)
    val OnEmerald = Color(0xFF041A0D)

    val Amber = Color(0xFFE5B869)
    val AmberSurface = Color(0xFF221D14)

    val Danger = Color(0xFFFF6B6B)
    val DangerSurface = Color(0xFF281517)

    val CheckerDarkA = Color(0xFF16181C)
    val CheckerDarkB = Color(0xFF1D2026)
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
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.7).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp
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
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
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
        letterSpacing = 0.4.sp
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

package com.rahilanwar.gif2sticker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class StudioPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceHover: Color,
    val border: Color,
    val borderSubtle: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val primary: Color,
    val onPrimary: Color,
    val emerald: Color,
    val emeraldMuted: Color,
    val onEmerald: Color,
    val amber: Color,
    val amberSurface: Color,
    val danger: Color,
    val dangerSurface: Color,
    val checkerDarkA: Color,
    val checkerDarkB: Color,
    val checkerLightA: Color,
    val checkerLightB: Color
)

private val DarkPalette = StudioPalette(
    isDark = true,
    canvas = Color(0xFF0B0C0E),
    surface = Color(0xFF131518),
    surfaceRaised = Color(0xFF1B1E23),
    surfaceHover = Color(0xFF23272E),
    border = Color(0xFF242830),
    borderSubtle = Color(0xFF1B1E24),
    ink = Color(0xFFF3F4F6),
    inkSecondary = Color(0xFF9EA5B0),
    inkMuted = Color(0xFF6B7280),
    primary = Color(0xFFF3F4F6),
    onPrimary = Color(0xFF0B0C0E),
    emerald = Color(0xFF2EC971),
    emeraldMuted = Color(0xFF10261A),
    onEmerald = Color(0xFF041A0D),
    amber = Color(0xFFE5B869),
    amberSurface = Color(0xFF221D14),
    danger = Color(0xFFFF6B6B),
    dangerSurface = Color(0xFF281517),
    checkerDarkA = Color(0xFF16181C),
    checkerDarkB = Color(0xFF1D2026),
    checkerLightA = Color(0xFFE9ECEF),
    checkerLightB = Color(0xFFD7DCE2)
)

private val LightPalette = StudioPalette(
    isDark = false,
    canvas = Color(0xFFF6F7F9),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFEEF0F3),
    surfaceHover = Color(0xFFE4E7EC),
    border = Color(0xFFDDE1E7),
    borderSubtle = Color(0xFFEBEEF2),
    ink = Color(0xFF111318),
    inkSecondary = Color(0xFF4B5563),
    inkMuted = Color(0xFF6B7280),
    primary = Color(0xFF111318),
    onPrimary = Color(0xFFFFFFFF),
    emerald = Color(0xFF169C53),
    emeraldMuted = Color(0xFFE6F6EC),
    onEmerald = Color(0xFFFFFFFF),
    amber = Color(0xFFB47815),
    amberSurface = Color(0xFFFCF4E3),
    danger = Color(0xFFDC3545),
    dangerSurface = Color(0xFFFCEBED),
    checkerDarkA = Color(0xFFE8EBEF),
    checkerDarkB = Color(0xFFDCE0E6),
    checkerLightA = Color(0xFFFFFFFF),
    checkerLightB = Color(0xFFEEF0F3)
)

val LocalStudioColors = staticCompositionLocalOf { DarkPalette }

/**
 * Dynamic theme token accessor. Automatically resolves to the active Dark or
 * Light palette inside Compose compositions.
 */
object StudioColors {
    val Canvas: Color @Composable get() = LocalStudioColors.current.canvas
    val Surface: Color @Composable get() = LocalStudioColors.current.surface
    val SurfaceRaised: Color @Composable get() = LocalStudioColors.current.surfaceRaised
    val SurfaceHover: Color @Composable get() = LocalStudioColors.current.surfaceHover
    val Border: Color @Composable get() = LocalStudioColors.current.border
    val BorderSubtle: Color @Composable get() = LocalStudioColors.current.borderSubtle
    val Ink: Color @Composable get() = LocalStudioColors.current.ink
    val InkSecondary: Color @Composable get() = LocalStudioColors.current.inkSecondary
    val InkMuted: Color @Composable get() = LocalStudioColors.current.inkMuted
    val Primary: Color @Composable get() = LocalStudioColors.current.primary
    val OnPrimary: Color @Composable get() = LocalStudioColors.current.onPrimary
    val Emerald: Color @Composable get() = LocalStudioColors.current.emerald
    val EmeraldMuted: Color @Composable get() = LocalStudioColors.current.emeraldMuted
    val OnEmerald: Color @Composable get() = LocalStudioColors.current.onEmerald
    val Amber: Color @Composable get() = LocalStudioColors.current.amber
    val AmberSurface: Color @Composable get() = LocalStudioColors.current.amberSurface
    val Danger: Color @Composable get() = LocalStudioColors.current.danger
    val DangerSurface: Color @Composable get() = LocalStudioColors.current.dangerSurface
    val CheckerDarkA: Color @Composable get() = LocalStudioColors.current.checkerDarkA
    val CheckerDarkB: Color @Composable get() = LocalStudioColors.current.checkerDarkB
    val CheckerLightA: Color @Composable get() = LocalStudioColors.current.checkerLightA
    val CheckerLightB: Color @Composable get() = LocalStudioColors.current.checkerLightB
}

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
fun Gif2StickerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surfaceRaised,
            onPrimaryContainer = palette.ink,
            secondary = palette.emerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.emeraldMuted,
            onSecondaryContainer = palette.emerald,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceRaised,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.border,
            outlineVariant = palette.borderSubtle,
            error = palette.danger,
            onError = Color(0xFF28080A),
            errorContainer = palette.dangerSurface,
            onErrorContainer = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.surfaceRaised,
            onPrimaryContainer = palette.ink,
            secondary = palette.emerald,
            onSecondary = palette.onEmerald,
            secondaryContainer = palette.emeraldMuted,
            onSecondaryContainer = palette.emerald,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceRaised,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.border,
            outlineVariant = palette.borderSubtle,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerSurface,
            onErrorContainer = palette.danger
        )
    }

    CompositionLocalProvider(LocalStudioColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}

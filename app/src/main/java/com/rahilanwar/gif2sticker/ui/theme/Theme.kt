package com.rahilanwar.gif2sticker.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
    val checkerA: Color,
    val checkerB: Color,
    val checkerDarkA: Color,
    val checkerDarkB: Color,
    val checkerLightA: Color,
    val checkerLightB: Color,
    val dockSurface: Color,
    val dockBorder: Color,
    val dockActivePill: Color,
    val toastSurface: Color,
    val onToast: Color,
    val frostedBadge: Color,
    val onFrostedBadge: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color
)

/** AMOLED Dark Mode — Default */
private val DarkPalette = StudioPalette(
    isDark = true,
    canvas = Color(0xFF000000),
    surface = Color(0xFF141414),
    surfaceRaised = Color(0xFF1E1E1E),
    surfaceHover = Color(0xFF262626),
    border = Color(0xFF262626),
    borderSubtle = Color(0xFF222222),
    ink = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFF8E8E93),
    inkMuted = Color(0xFF6E6E73),
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    emerald = Color(0xFF22C55E),
    emeraldMuted = Color(0x1F22C55E), // rgba(34, 197, 94, 0.12)
    onEmerald = Color(0xFF000000),
    amber = Color(0xFFF59E0B),
    amberSurface = Color(0x1FF59E0B),
    danger = Color(0xFFFF453A),
    dangerSurface = Color(0x24FF453A),
    checkerA = Color(0xFF1A1A1A),
    checkerB = Color(0xFF141414),
    checkerDarkA = Color(0xFF1A1A1A),
    checkerDarkB = Color(0xFF141414),
    checkerLightA = Color(0xFFFFFFFF),
    checkerLightB = Color(0xFFF2F2F7),
    dockSurface = Color(0xE0141414), // rgba(20, 20, 20, 0.88)
    dockBorder = Color(0xFF2A2A2A),
    dockActivePill = Color(0xFF262626),
    toastSurface = Color(0xFF18181B),
    onToast = Color(0xFFFFFFFF),
    frostedBadge = Color(0xA6111111), // rgba(17, 17, 17, 0.65)
    onFrostedBadge = Color(0xFFFFFFFF),
    shimmerBase = Color(0xFF1C1C1E),
    shimmerHighlight = Color(0xFF2C2C2E)
)

/** Light Mode — Crisp Neutral Minimalist */
private val LightPalette = StudioPalette(
    isDark = false,
    canvas = Color(0xFFF5F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFEFEFF4),
    surfaceHover = Color(0xFFE5E5EA),
    border = Color(0xFFE5E5EA),
    borderSubtle = Color(0xFFEBEBF0),
    ink = Color(0xFF111111),
    inkSecondary = Color(0xFF6E6E73),
    inkMuted = Color(0xFF8E8E93),
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFFFFFF),
    emerald = Color(0xFF16A34A),
    emeraldMuted = Color(0x1A16A34A), // rgba(22, 163, 74, 0.10)
    onEmerald = Color(0xFFFFFFFF),
    amber = Color(0xFFD97706),
    amberSurface = Color(0x1AD97706),
    danger = Color(0xFFDC2626),
    dangerSurface = Color(0x1ADC2626),
    checkerA = Color(0xFFF2F2F7),
    checkerB = Color(0xFFFFFFFF),
    checkerDarkA = Color(0xFF1A1A1A),
    checkerDarkB = Color(0xFF141414),
    checkerLightA = Color(0xFFFFFFFF),
    checkerLightB = Color(0xFFF2F2F7),
    dockSurface = Color(0xE0FFFFFF), // rgba(255, 255, 255, 0.88)
    dockBorder = Color(0xFFE5E5EA),
    dockActivePill = Color(0xFFEFEFF4),
    toastSurface = Color(0xFF18181B),
    onToast = Color(0xFFFFFFFF),
    frostedBadge = Color(0xA6111111), // rgba(17, 17, 17, 0.65)
    onFrostedBadge = Color(0xFFFFFFFF),
    shimmerBase = Color(0xFFEBEBF0),
    shimmerHighlight = Color(0xFFF7F7FA)
)

val LocalStudioColors = staticCompositionLocalOf { DarkPalette }

/**
 * Dynamic semantic theme token accessor. Automatically resolves to the active
 * Dark or Light palette with smooth 200ms transitions inside Compose compositions.
 */
object StudioColors {
    val IsDark: Boolean @Composable get() = LocalStudioColors.current.isDark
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
    val CheckerA: Color @Composable get() = LocalStudioColors.current.checkerA
    val CheckerB: Color @Composable get() = LocalStudioColors.current.checkerB
    val CheckerDarkA: Color @Composable get() = LocalStudioColors.current.checkerDarkA
    val CheckerDarkB: Color @Composable get() = LocalStudioColors.current.checkerDarkB
    val CheckerLightA: Color @Composable get() = LocalStudioColors.current.checkerLightA
    val CheckerLightB: Color @Composable get() = LocalStudioColors.current.checkerLightB
    val DockSurface: Color @Composable get() = LocalStudioColors.current.dockSurface
    val DockBorder: Color @Composable get() = LocalStudioColors.current.dockBorder
    val DockActivePill: Color @Composable get() = LocalStudioColors.current.dockActivePill
    val ToastSurface: Color @Composable get() = LocalStudioColors.current.toastSurface
    val OnToast: Color @Composable get() = LocalStudioColors.current.onToast
    val FrostedBadge: Color @Composable get() = LocalStudioColors.current.frostedBadge
    val OnFrostedBadge: Color @Composable get() = LocalStudioColors.current.onFrostedBadge
    val ShimmerBase: Color @Composable get() = LocalStudioColors.current.shimmerBase
    val ShimmerHighlight: Color @Composable get() = LocalStudioColors.current.shimmerHighlight
}

private val StudioTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.68).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.64).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.36).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.16).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    )
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
private fun animateThemeColor(target: Color, label: String): Color {
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 200),
        label = label
    )
    return color
}

@Composable
fun Gif2StickerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) DarkPalette else LightPalette
    val palette = StudioPalette(
        isDark = darkTheme,
        canvas = animateThemeColor(target.canvas, "canvas"),
        surface = animateThemeColor(target.surface, "surface"),
        surfaceRaised = animateThemeColor(target.surfaceRaised, "surfaceRaised"),
        surfaceHover = animateThemeColor(target.surfaceHover, "surfaceHover"),
        border = animateThemeColor(target.border, "border"),
        borderSubtle = animateThemeColor(target.borderSubtle, "borderSubtle"),
        ink = animateThemeColor(target.ink, "ink"),
        inkSecondary = animateThemeColor(target.inkSecondary, "inkSecondary"),
        inkMuted = animateThemeColor(target.inkMuted, "inkMuted"),
        primary = animateThemeColor(target.primary, "primary"),
        onPrimary = animateThemeColor(target.onPrimary, "onPrimary"),
        emerald = animateThemeColor(target.emerald, "emerald"),
        emeraldMuted = animateThemeColor(target.emeraldMuted, "emeraldMuted"),
        onEmerald = animateThemeColor(target.onEmerald, "onEmerald"),
        amber = animateThemeColor(target.amber, "amber"),
        amberSurface = animateThemeColor(target.amberSurface, "amberSurface"),
        danger = animateThemeColor(target.danger, "danger"),
        dangerSurface = animateThemeColor(target.dangerSurface, "dangerSurface"),
        checkerA = animateThemeColor(target.checkerA, "checkerA"),
        checkerB = animateThemeColor(target.checkerB, "checkerB"),
        checkerDarkA = target.checkerDarkA,
        checkerDarkB = target.checkerDarkB,
        checkerLightA = target.checkerLightA,
        checkerLightB = target.checkerLightB,
        dockSurface = animateThemeColor(target.dockSurface, "dockSurface"),
        dockBorder = animateThemeColor(target.dockBorder, "dockBorder"),
        dockActivePill = animateThemeColor(target.dockActivePill, "dockActivePill"),
        toastSurface = target.toastSurface,
        onToast = target.onToast,
        frostedBadge = target.frostedBadge,
        onFrostedBadge = target.onFrostedBadge,
        shimmerBase = animateThemeColor(target.shimmerBase, "shimmerBase"),
        shimmerHighlight = animateThemeColor(target.shimmerHighlight, "shimmerHighlight")
    )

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
            onError = Color.White,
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

package com.dayzero.app.ui.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * DAYZERO design tokens. Palette is deliberately two colours (#FFFFFF, #000000) plus one secondary text
 * grey (#777777) and strictly neutral (R=G=B) greys for hairlines and fills. No tints, no accents.
 */
object Dz {
    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF000000)
    /** Secondary text. */
    val Muted = Color(0xFF777777)
    /** Hairline borders and dividers. */
    val Hairline = Color(0xFFE9E9E9)
    /** Slightly stronger outline for secondary buttons and focused controls. */
    val Outline = Color(0xFFCFCFCF)
    /** Tracks and input wells. Neutral grey, never off-white tinted. */
    val Fill = Color(0xFFF4F4F4)
    /** Disabled / de-emphasised text. */
    val Faint = Color(0xFFB5B5B5)

    // Legacy aliases kept so older call-sites keep compiling.
    val Surface = Fill
    val Divider = Hairline
    val Ink = Black
    val Edge = Black
    val Alert = Black
}

/** One spacing scale for the whole app. */
object DzSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    /** Horizontal screen margin. */
    val screen = 24.dp
    /** Space reserved under scrolling content for the floating navigation bar. */
    val navClearance = 104.dp
}

/** One radius scale. */
object DzRadius {
    val card = RoundedCornerShape(22.dp)
    val row = RoundedCornerShape(16.dp)
    val button = RoundedCornerShape(18.dp)
    val pill = RoundedCornerShape(14.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val dialog = RoundedCornerShape(28.dp)
    val bar = RoundedCornerShape(32.dp)
}

/** Kept for call-sites that predate [DzRadius]. */
val DzCorner = DzRadius.card

private val colors = lightColorScheme(
    primary = Dz.Black, onPrimary = Dz.White,
    primaryContainer = Dz.Fill, onPrimaryContainer = Dz.Black,
    secondary = Dz.Black, onSecondary = Dz.White,
    secondaryContainer = Dz.Fill, onSecondaryContainer = Dz.Black,
    tertiary = Dz.Black, onTertiary = Dz.White,
    background = Dz.White, onBackground = Dz.Black,
    surface = Dz.White, onSurface = Dz.Black,
    surfaceVariant = Dz.Fill, onSurfaceVariant = Dz.Muted,
    surfaceTint = Dz.White,
    surfaceContainerLowest = Dz.White, surfaceContainerLow = Dz.White, surfaceContainer = Dz.White,
    surfaceContainerHigh = Dz.White, surfaceContainerHighest = Dz.White,
    outline = Dz.Outline, outlineVariant = Dz.Hairline,
    scrim = Dz.Black,
)

private val sans = FontFamily.SansSerif

/** Size-specific tracking: tight on big numerals, slightly open on small caps. All sizes in sp so Dynamic-Type-style scaling works. */
private val type = Typography(
    displayLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Light, fontSize = 72.sp, lineHeight = 76.sp, letterSpacing = (-2.5).sp, fontFeatureSettings = "tnum"),
    displayMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Light, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-2).sp, fontFeatureSettings = "tnum"),
    displaySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp, fontFeatureSettings = "tnum"),
    headlineLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = 0.5.sp),
    headlineMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.8).sp, fontFeatureSettings = "tnum"),
    titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp),
)

/** True when the user turned system animations off. Movement is then replaced by short fades. */
val LocalReduceMotion = compositionLocalOf { false }

/** DAYZERO is deliberately light-only: pure white, deep black. */
@Composable
fun DayZeroTheme(content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val reduce = remember {
        runCatching {
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    CompositionLocalProvider(LocalReduceMotion provides reduce) {
        MaterialTheme(colorScheme = colors, typography = type, content = content)
    }
}

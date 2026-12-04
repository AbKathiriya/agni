package com.akash.agni.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.akash.agni.R
import com.akash.agni.data.ThemeMode

/* ---------- Type ---------- */

val Display = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val Body = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private val AppTypography = Typography(
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-1.2).sp),
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

/** Big numbers (calories, timers, stats): Space Grotesk, tight and tabular. */
val NumberStyle = TextStyle(
    fontFamily = Display, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp,
    fontFeatureSettings = "tnum",
)

/* ---------- Color ---------- */

private val Ember = Color(0xFFFF7A2F)
private val EmberDeep = Color(0xFFF0442A)
private val Amber = Color(0xFFFFB547)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color(0xFF1C0D03),
    primaryContainer = Color(0xFF33200F),
    onPrimaryContainer = Color(0xFFFFDCC4),
    secondary = Color(0xFF7CC0FF),
    onSecondary = Color(0xFF06192B),
    secondaryContainer = Color(0xFF10263A),
    onSecondaryContainer = Color(0xFFCFE6FF),
    tertiary = Color(0xFFFFC15E),
    tertiaryContainer = Color(0xFF2E2414),
    onTertiaryContainer = Color(0xFFFFE6BD),
    background = Color(0xFF0C0D0F),
    onBackground = Color(0xFFF4F1EA),
    surface = Color(0xFF16181B),
    onSurface = Color(0xFFF4F1EA),
    surfaceVariant = Color(0xFF24272B),
    onSurfaceVariant = Color(0xFFA3A8AE),
    surfaceContainerLowest = Color(0xFF0C0D0F),
    surfaceContainerLow = Color(0xFF131518),
    surfaceContainer = Color(0xFF16181B),
    surfaceContainerHigh = Color(0xFF1C1F22),
    surfaceContainerHighest = Color(0xFF24272B),
    outline = Color(0xFF3A3E44),
    outlineVariant = Color(0xFF25282D),
    error = Color(0xFFFF6B6B),
)

private val Light = lightColorScheme(
    primary = Color(0xFFB9470A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE7D6),
    onPrimaryContainer = Color(0xFF3A1600),
    secondary = Color(0xFF1F6FC5),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1EEFC),
    onSecondaryContainer = Color(0xFF07294D),
    tertiary = Color(0xFF8A5A00),
    tertiaryContainer = Color(0xFFFFF0D6),
    onTertiaryContainer = Color(0xFF2B1C00),
    background = Color(0xFFF6F3EE),
    onBackground = Color(0xFF16171A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16171A),
    surfaceVariant = Color(0xFFEFEBE4),
    onSurfaceVariant = Color(0xFF5B6067),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF9F6),
    surfaceContainer = Color(0xFFF6F3EE),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFEFEBE4),
    outline = Color(0xFFD3CEC5),
    outlineVariant = Color(0xFFE9E5DD),
    error = Color(0xFFB3261E),
)

/** Brand extras Material's scheme doesn't have: the ember gradient and per-metric accents. */
@Immutable
data class AgniColors(
    val dark: Boolean,
    val ember: Brush,
    val emberColors: List<Color>,
    val onEmber: Color,
    val protein: Color,
    val steps: Color,
    val gold: Color,
    val success: Color,
    val cardBorder: Color,
)

private val emberStops = listOf(Amber, Ember, EmberDeep)

private val DarkExtras = AgniColors(
    dark = true,
    ember = Brush.linearGradient(emberStops),
    emberColors = emberStops,
    onEmber = Color(0xFF1C0D03),
    protein = Color(0xFF7CC0FF),
    steps = Color(0xFF7BE0B0),
    gold = Color(0xFFFFC15E),
    success = Color(0xFF6FD69C),
    cardBorder = Color(0x14FFFFFF),
)

private val LightExtras = AgniColors(
    dark = false,
    ember = Brush.linearGradient(listOf(Color(0xFFFF9A3D), Color(0xFFE8551A), Color(0xFFC8360F))),
    emberColors = listOf(Color(0xFFFF9A3D), Color(0xFFE8551A), Color(0xFFC8360F)),
    onEmber = Color(0xFFFFFFFF),
    protein = Color(0xFF1F6FC5),
    steps = Color(0xFF13845A),
    gold = Color(0xFF9A6500),
    success = Color(0xFF13845A),
    cardBorder = Color(0x0F000000),
)

val LocalAgniColors = staticCompositionLocalOf { DarkExtras }

object Agni {
    val colors: AgniColors
        @Composable get() = LocalAgniColors.current
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun AgniTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalAgniColors provides if (dark) DarkExtras else LightExtras) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

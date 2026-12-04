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
import com.akash.agni.data.AccentPalette
import com.akash.agni.data.ThemeMode
import androidx.compose.ui.graphics.lerp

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

/**
 * One accent palette. Every palette keeps the same neutral backgrounds; what changes is the hero
 * gradient (rings, buttons, progress), the primary color and the per-metric colors.
 */
@Immutable
data class Palette(
    val label: String,
    val gradDark: List<Color>,
    val gradLight: List<Color>,
    val primaryDark: Color,
    val primaryLight: Color,
    val onGradDark: Color,
    val onGradLight: Color,
    val proteinDark: Color, val proteinLight: Color,
    val stepsDark: Color, val stepsLight: Color,
    val goldDark: Color, val goldLight: Color,
)

val Palettes: Map<AccentPalette, Palette> = mapOf(
    AccentPalette.EMBER to Palette(
        "Ember",
        gradDark = listOf(Color(0xFFFFB547), Color(0xFFFF7A2F), Color(0xFFF0442A)),
        gradLight = listOf(Color(0xFFFF9A3D), Color(0xFFE8551A), Color(0xFFC8360F)),
        primaryDark = Color(0xFFFF8A3D), primaryLight = Color(0xFFB9470A),
        onGradDark = Color(0xFF1C0D03), onGradLight = Color.White,
        proteinDark = Color(0xFF7CC0FF), proteinLight = Color(0xFF1F6FC5),
        stepsDark = Color(0xFF7BE0B0), stepsLight = Color(0xFF13845A),
        goldDark = Color(0xFFFFC15E), goldLight = Color(0xFF9A6500),
    ),
    AccentPalette.PULSE to Palette(
        "Pulse",
        gradDark = listOf(Color(0xFFFF9F45), Color(0xFFFF3D7F), Color(0xFFB04DFF)),
        gradLight = listOf(Color(0xFFFF8A2B), Color(0xFFE91E63), Color(0xFF8E24D9)),
        primaryDark = Color(0xFFFF5C93), primaryLight = Color(0xFFC2185B),
        onGradDark = Color.White, onGradLight = Color.White,
        proteinDark = Color(0xFF4CC9F0), proteinLight = Color(0xFF0B7FAB),
        stepsDark = Color(0xFF2EE6A8), stepsLight = Color(0xFF0E8A63),
        goldDark = Color(0xFFFFC857), goldLight = Color(0xFF9A6500),
    ),
    AccentPalette.VOLT to Palette(
        "Volt",
        gradDark = listOf(Color(0xFFF2FF6B), Color(0xFFB8F23A), Color(0xFF4ED66B)),
        gradLight = listOf(Color(0xFFC9EE2E), Color(0xFF8BD12B), Color(0xFF3BB55A)),
        primaryDark = Color(0xFFC6F24E), primaryLight = Color(0xFF3F6E00),
        onGradDark = Color(0xFF0E1405), onGradLight = Color(0xFF0E1405),
        proteinDark = Color(0xFFA18CFF), proteinLight = Color(0xFF5B45D6),
        stepsDark = Color(0xFF5EEAD4), stepsLight = Color(0xFF0F7C70),
        goldDark = Color(0xFFFFD166), goldLight = Color(0xFF9A6500),
    ),
    AccentPalette.AURORA to Palette(
        "Aurora",
        gradDark = listOf(Color(0xFF4FE3F5), Color(0xFF5B8CFF), Color(0xFFA66BFF)),
        gradLight = listOf(Color(0xFF14B8D4), Color(0xFF3D6DF2), Color(0xFF8A4DF0)),
        primaryDark = Color(0xFF7FA8FF), primaryLight = Color(0xFF2F5BD8),
        onGradDark = Color.White, onGradLight = Color.White,
        proteinDark = Color(0xFFFF8A65), proteinLight = Color(0xFFC2471B),
        stepsDark = Color(0xFF4ADE80), stepsLight = Color(0xFF15803D),
        goldDark = Color(0xFFFFD166), goldLight = Color(0xFF9A6500),
    ),
)

private val DarkBg = Color(0xFF0B0C0E)

private fun darkScheme(p: Palette) = darkColorScheme(
    primary = p.primaryDark,
    onPrimary = p.onGradDark,
    primaryContainer = lerp(DarkBg, p.primaryDark, 0.20f),
    onPrimaryContainer = lerp(p.primaryDark, Color.White, 0.55f),
    secondary = p.proteinDark,
    onSecondary = Color(0xFF06192B),
    secondaryContainer = lerp(DarkBg, p.proteinDark, 0.16f),
    onSecondaryContainer = lerp(p.proteinDark, Color.White, 0.6f),
    tertiary = p.goldDark,
    tertiaryContainer = lerp(DarkBg, p.goldDark, 0.16f),
    onTertiaryContainer = lerp(p.goldDark, Color.White, 0.5f),
    background = DarkBg,
    onBackground = Color(0xFFF4F2EE),
    surface = Color(0xFF16181B),
    onSurface = Color(0xFFF4F2EE),
    surfaceVariant = Color(0xFF24272B),
    onSurfaceVariant = Color(0xFFA3A8AE),
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = Color(0xFF131518),
    surfaceContainer = Color(0xFF16181B),
    surfaceContainerHigh = Color(0xFF1C1F22),
    surfaceContainerHighest = Color(0xFF24272B),
    outline = Color(0xFF3A3E44),
    outlineVariant = Color(0xFF25282D),
    error = Color(0xFFFF6B6B),
)

private fun lightScheme(p: Palette) = lightColorScheme(
    primary = p.primaryLight,
    onPrimary = Color.White,
    primaryContainer = lerp(Color.White, p.primaryLight, 0.12f),
    onPrimaryContainer = lerp(p.primaryLight, Color.Black, 0.45f),
    secondary = p.proteinLight,
    onSecondary = Color.White,
    secondaryContainer = lerp(Color.White, p.proteinLight, 0.12f),
    onSecondaryContainer = lerp(p.proteinLight, Color.Black, 0.5f),
    tertiary = p.goldLight,
    tertiaryContainer = Color(0xFFFFF0D6),
    onTertiaryContainer = Color(0xFF2B1C00),
    background = Color(0xFFF6F4F0),
    onBackground = Color(0xFF16171A),
    surface = Color.White,
    onSurface = Color(0xFF16171A),
    surfaceVariant = Color(0xFFEFECE6),
    onSurfaceVariant = Color(0xFF5B6067),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF7),
    surfaceContainer = Color(0xFFF6F4F0),
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFEFECE6),
    outline = Color(0xFFD3CEC5),
    outlineVariant = Color(0xFFE9E6DF),
    error = Color(0xFFB3261E),
)

/** Brand extras Material's scheme doesn't have: the hero gradient and per-metric accents. */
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
    /** Soft color for the glow behind the top of main screens. */
    val glow: Color,
)

private fun extras(p: Palette, dark: Boolean): AgniColors {
    val grad = if (dark) p.gradDark else p.gradLight
    return AgniColors(
        dark = dark,
        ember = Brush.linearGradient(grad),
        emberColors = grad,
        onEmber = if (dark) p.onGradDark else p.onGradLight,
        protein = if (dark) p.proteinDark else p.proteinLight,
        steps = if (dark) p.stepsDark else p.stepsLight,
        gold = if (dark) p.goldDark else p.goldLight,
        success = if (dark) Color(0xFF6FD69C) else Color(0xFF13845A),
        cardBorder = if (dark) Color(0x14FFFFFF) else Color(0x0F000000),
        glow = grad[1].copy(alpha = if (dark) 0.22f else 0.16f),
    )
}

val LocalAgniColors = staticCompositionLocalOf { extras(Palettes.getValue(AccentPalette.EMBER), true) }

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
fun AgniTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    palette: AccentPalette = AccentPalette.EMBER,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val p = Palettes.getValue(palette)
    CompositionLocalProvider(LocalAgniColors provides extras(p, dark)) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme(p) else lightScheme(p),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

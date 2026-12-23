package com.akash.agni.ui.poster

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.akash.agni.data.DayKind
import com.akash.agni.figure.FigureColors

private val LocalPosterScheme = staticCompositionLocalOf { posterScheme(DayKind.LEGS, false) }

object PosterTheme {
    val colors: PosterScheme
        @Composable @ReadOnlyComposable get() = LocalPosterScheme.current

    /** The athlete's colors on the current poster. */
    val figureColors: FigureColors
        @Composable @ReadOnlyComposable get() = figureColorsFor(colors.kind, colors.dark)
}

fun figureColorsFor(kind: DayKind, dark: Boolean): FigureColors = when {
    dark -> FigureColors.Dark
    kind == DayKind.UPPER -> FigureColors.Upper
    else -> FigureColors.Default
}

/**
 * The theme of one screen: the colors of its kind of day, plus a Material 3 theme that matches, so that
 * dialogs, text fields and switches look right inside it. Also sets the system bar icon color.
 *
 * `PosterTheme(DayKind.LEGS, dark = isDark) { PosterScaffold(...) }`
 */
@Composable
fun PosterTheme(kind: DayKind, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = posterScheme(kind, dark)
    SystemBarIcons(dark)
    MaterialTheme(colorScheme = materialScheme(c), typography = PosterMaterialType, shapes = PosterShapes) {
        CompositionLocalProvider(LocalPosterScheme provides c, LocalContentColor provides c.onSheet, content = content)
    }
}

private fun materialScheme(c: PosterScheme) = (if (c.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = c.selected,
    onPrimary = c.onSelected,
    primaryContainer = c.accent,
    onPrimaryContainer = c.onAccent,
    secondary = c.selected,
    onSecondary = c.onSelected,
    secondaryContainer = c.accent,
    onSecondaryContainer = c.onAccent,
    tertiary = c.selected,
    onTertiary = c.onSelected,
    background = c.sheet,
    onBackground = c.onSheet,
    surface = c.sheet,
    onSurface = c.onSheet,
    surfaceVariant = c.mist,
    onSurfaceVariant = c.onSheetVariant,
    surfaceContainerLowest = c.sheet,
    surfaceContainerLow = c.sheet,
    surfaceContainer = c.sheet,
    surfaceContainerHigh = c.mist,
    surfaceContainerHighest = c.mist,
    surfaceTint = Color.Transparent,
    // Snackbars are drawn in the inverse colors; without these their action cannot be read.
    inverseSurface = if (c.dark) PosterColors.White else PosterColors.Ink,
    inverseOnSurface = if (c.dark) PosterColors.Ink else PosterColors.White,
    inversePrimary = if (c.dark) PosterColors.Indigo else PosterColors.Genda,
    outline = c.navIdle,
    outlineVariant = c.line,
    error = if (c.dark) Color(0xFFFFB4A6) else Color(0xFF9C2412),
    onError = if (c.dark) Color(0xFF5F1509) else Color.White,
)

private val PosterShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val PosterMaterialType = Typography(
    displayLarge = PosterType.poster(58.sp, .9f),
    displayMedium = PosterType.poster(46.sp, .9f),
    displaySmall = PosterType.poster(38.sp, .95f),
    headlineLarge = PosterType.poster(36.sp, .95f),
    headlineMedium = PosterType.poster(32.sp, 1f),
    headlineSmall = PosterType.poster(28.sp, 1f),
    titleLarge = PosterType.text(21.sp, 700, 1.2f),
    titleMedium = PosterType.heading,
    titleSmall = PosterType.text(16.sp, 700, 1.25f),
    bodyLarge = PosterType.row,
    bodyMedium = PosterType.detail,
    bodySmall = PosterType.text(14.sp, 450),
    labelLarge = PosterType.text(17.sp, 700, 1.15f),
    labelMedium = PosterType.label,
    labelSmall = PosterType.caption,
)

/** Dark icons on the light posters, light icons on the dark ones. The old value comes back on leave. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, dark) {
        val window = view.context.activity()?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val status = bars?.isAppearanceLightStatusBars
        val navigation = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = !dark
        bars?.isAppearanceLightNavigationBars = !dark
        onDispose {
            if (status != null) bars.isAppearanceLightStatusBars = status
            if (navigation != null) bars.isAppearanceLightNavigationBars = navigation
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

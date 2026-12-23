package com.akash.agni.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import com.akash.agni.R
import com.akash.agni.data.DayKind

/**
 * The few poster colors of the phone that the watch needs (see the phone's PosterColors), so that both show
 * the same day in the same color.
 */
object WatchColors {
    val Ink = Color(0xFF1C1646)
    /** The dark face of the design. The dimmed screen uses true black instead. */
    val Night = Color(0xFF0D0A22)
    val NightCard = Color(0xFF2A2358)
    val Lilac = Color(0xFFCFC6F2)
    val White = Color(0xFFFFFFFF)
    val Genda = Color(0xFFFFB21A)
    val Sindoor = Color(0xFFF4664C)
    val Peacock = Color(0xFF2BA3A0)
    val Sky = Color(0xFF9ED2FF)
    /** Quiet text on the dimmed screen. */
    val Dim = Color(0xFFB4B4B4)
}

val DayKind.hue: Color
    get() = when (this) {
        DayKind.LEGS -> WatchColors.Genda
        DayKind.UPPER -> WatchColors.Sindoor
        DayKind.FULL -> WatchColors.Peacock
        DayKind.WALK -> WatchColors.Sky
        DayKind.REST -> WatchColors.Lilac
    }

/** The band that the athlete stands on. */
val DayKind.floor: Color
    get() = when (this) {
        DayKind.LEGS -> Color(0xFFF7A000)
        DayKind.UPPER -> Color(0xFFE4523A)
        DayKind.FULL -> Color(0xFF1E8C8A)
        DayKind.WALK -> Color(0xFF83C2F7)
        DayKind.REST -> Color(0xFFBDB2E8)
    }

@OptIn(ExperimentalTextApi::class)
private fun anek(weight: Int, width: Float) = Font(
    R.font.anek_latin,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

private val Condensed = FontFamily(anek(800, 75f))
private val Plain = FontFamily(anek(400, 100f), anek(500, 100f), anek(600, 100f), anek(700, 100f))
private val Centered = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** The phone's type: Anek Latin, condensed and heavy for titles and numbers, normal width for the rest. */
object WatchType {
    fun poster(size: TextUnit, color: Color = Color.Unspecified) = TextStyle(
        color = color,
        fontFamily = Condensed,
        fontWeight = FontWeight(800),
        fontSize = size,
        lineHeight = .9.em,
        letterSpacing = (-.01).em,
        // Digits of one width, so that a running clock does not jitter.
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center,
        lineHeightStyle = Centered,
    )

    fun text(size: TextUnit, weight: Int = 600, color: Color = Color.Unspecified) = TextStyle(
        color = color,
        fontFamily = Plain,
        fontWeight = FontWeight(weight),
        fontSize = size,
        lineHeight = 1.15.em,
        textAlign = TextAlign.Center,
        lineHeightStyle = Centered,
    )
}

/** Material 3 in the colors of one kind of day. */
@Composable
fun AgniWearTheme(kind: DayKind, content: @Composable () -> Unit) {
    val colors = ColorScheme(
        primary = kind.hue,
        primaryDim = kind.floor,
        onPrimary = WatchColors.Ink,
        primaryContainer = kind.hue,
        onPrimaryContainer = WatchColors.Ink,
        secondary = WatchColors.Lilac,
        onSecondary = WatchColors.Ink,
        background = WatchColors.Night,
        onBackground = WatchColors.White,
        surfaceContainerLow = WatchColors.NightCard,
        surfaceContainer = WatchColors.NightCard,
        surfaceContainerHigh = WatchColors.NightCard,
        onSurface = WatchColors.White,
        onSurfaceVariant = WatchColors.Lilac,
    )
    MaterialTheme(colorScheme = colors, content = content)
}

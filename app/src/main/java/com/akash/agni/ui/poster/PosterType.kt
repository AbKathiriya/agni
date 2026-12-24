package com.akash.agni.ui.poster

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.akash.agni.R

@OptIn(ExperimentalTextApi::class)
private fun anek(weight: Int, width: Float) = Font(
    R.font.anek_latin,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** Anek Latin, condensed and heavy, for titles and big numbers. */
val PosterFamily = FontFamily(anek(800, 75f))

/** Anek Latin at normal width, for everything else. */
val TextFamily = FontFamily(anek(450, 100f), anek(500, 100f), anek(550, 100f), anek(600, 100f), anek(650, 100f), anek(700, 100f))

/** The type of the design. `Text("Set 2 of 3", style = PosterType.body)`. */
object PosterType {
    /** Condensed heavy display text: titles, numbers, timers. A running clock adds "tnum" (see [BigTimer]). */
    fun poster(size: TextUnit, lineHeight: Float = .86f) = TextStyle(
        fontFamily = PosterFamily,
        fontWeight = FontWeight(800),
        fontSize = size,
        lineHeight = lineHeight.em,
        letterSpacing = (-.015).em,
        lineHeightStyle = Centered,
    )

    fun text(size: TextUnit, weight: Int = 500, lineHeight: Float = 1.3f) = TextStyle(
        fontFamily = TextFamily,
        fontWeight = FontWeight(weight),
        fontSize = size,
        lineHeight = lineHeight.em,
        lineHeightStyle = Centered,
    )

    /** The day name above a poster. */
    val day = text(19.sp, 600, 1.2f)
    /** A question or section title in a sheet. */
    val heading = text(18.sp, 700, 1.2f)
    /** The reason under a title. */
    val body = text(18.sp, 550, 1.28f)
    /** A step or a result. */
    val strong = text(18.sp, 650, 1.25f)
    val row = text(17.sp, 500, 1.25f)
    val detail = text(16.sp, 450, 1.3f)
    val label = text(15.sp, 500, 1.15f)
    val caption = text(13.sp, 500, 1.2f)
    val button = text(19.sp, 700, 1.1f)
}

private val Centered = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

package com.akash.agni.ui.poster

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** True when [text] in [style] fits [width] in [maxLines] lines without a word cut in two. */
private fun TextMeasurer.fits(text: String, style: TextStyle, width: Int, maxLines: Int): Boolean {
    val result = measure(text, style, constraints = Constraints(maxWidth = width))
    if (result.lineCount > maxLines || result.didOverflowWidth) return false
    return (0 until result.lineCount - 1).all { line ->
        val end = result.getLineEnd(line)
        end >= text.length || text[end - 1].isWhitespace() || text[end - 1] == '-' || text[end].isWhitespace()
    }
}

/**
 * Display text that takes the largest size up to [size] at which it fits in [maxLines] lines. [sample] is
 * measured instead of the text, so that a changing number keeps its size.
 */
@Composable
private fun FittedText(
    text: String,
    sample: String,
    size: TextUnit,
    maxLines: Int,
    lineHeight: Float,
    color: Color,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val width = constraints.maxWidth
        val style = remember(sample, size, maxLines, lineHeight, width, density) {
            // Display text is already huge, so it follows the font setting only a little.
            val target = size.value * density.density * minOf(density.fontScale, 1.15f)
            fun at(px: Float) = PosterType.poster(with(density) { px.toSp() }, lineHeight)
            var low = 20f
            var high = target
            if (measurer.fits(sample, at(high), width, maxLines)) low = high
            while (high - low > 1f) {
                val mid = (low + high) / 2
                if (measurer.fits(sample, at(mid), width, maxLines)) low = mid else high = mid
            }
            at(low)
        }
        Text(text, color = color, style = style, maxLines = maxLines)
    }
}

/**
 * The title of a poster: as large as fits in [maxLines] lines, never with a word cut in two.
 * A "\n" in [text] sets the break. It is a heading for screen readers.
 *
 * `PosterTitle("Legs are\nready.")`
 */
@Composable
fun PosterTitle(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 106.sp,
    maxLines: Int = 2,
    lineHeight: Float = .85f,
    color: Color = LocalContentColor.current,
) {
    FittedText(text, text, size, maxLines, lineHeight, color, modifier.semantics { heading() })
}

/**
 * One large number or time on one line, with digits of equal width.
 *
 * `BigNumber("12", size = 210.sp)`
 */
@Composable
fun BigNumber(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 104.sp,
    color: Color = LocalContentColor.current,
) {
    val sample = remember(text) { text.replace(Regex("[0-9]"), "0") }
    FittedText(text, sample, size, 1, .86f, color, modifier)
}

/**
 * A countdown or stopwatch as m:ss that does not jump while the digits change.
 *
 * `BigTimer(48, description = "48 seconds of rest left")`
 */
@Composable
fun BigTimer(
    seconds: Int,
    modifier: Modifier = Modifier,
    size: TextUnit = 208.sp,
    color: Color = LocalContentColor.current,
    description: String? = null,
) {
    val s = seconds.coerceAtLeast(0)
    val spoken = description ?: "${s / 60} minutes ${s % 60} seconds"
    BigNumber(
        "${s / 60}:${(s % 60).toString().padStart(2, '0')}",
        modifier.semantics { contentDescription = spoken },
        size,
        color,
    )
}

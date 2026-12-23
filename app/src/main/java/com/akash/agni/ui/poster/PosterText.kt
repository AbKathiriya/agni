package com.akash.agni.ui.poster

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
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
import kotlin.math.roundToInt

/** True when [text] in [style] fits [width] in [maxLines] lines without a word cut in two. */
private fun TextMeasurer.fits(text: String, style: TextStyle, width: Int, maxLines: Int): Boolean {
    val result = measure(text, style, constraints = Constraints(maxWidth = width))
    if (result.lineCount > maxLines || result.didOverflowWidth) return false
    return (0 until result.lineCount - 1).all { line ->
        val end = result.getLineEnd(line)
        end >= text.length || text[end - 1].isWhitespace() || text[end - 1] == '-' || text[end].isWhitespace()
    }
}

/** Lets [PosterScaffold] learn where the last line of its title ends, so the athlete can rise beside it. */
internal val LocalTitleEnd = compositionLocalOf<((Float) -> Unit)?> { null }

/** The height of one line of Anek Latin, in ems. */
private const val NATURAL_LINE = 1.1f

/**
 * Cuts the room that Compose keeps above the first and below the last line when [lineHeight] is tighter than
 * the font, so that display text sits where the design (CSS line boxes) has it.
 */
private fun Modifier.tight(lineHeight: Float, size: TextUnit) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val trim = ((NATURAL_LINE - lineHeight) * size.toPx()).roundToInt().coerceAtLeast(0)
    layout(placeable.width, (placeable.height - trim).coerceAtLeast(0)) { placeable.place(0, -trim / 2) }
}

/** A number in the poster face with an exact line box, for tiles and cards. */
@Composable
internal fun PosterNumber(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    lineHeight: Float = 1f,
    color: Color = LocalContentColor.current,
) {
    Text(text, modifier.tight(lineHeight, size), color = color, style = PosterType.poster(size, lineHeight), maxLines = 1)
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
    features: String? = null,
    onLastLine: ((Float) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val width = constraints.maxWidth
        val style = remember(sample, size, maxLines, lineHeight, width, density, features) {
            // Display text is already huge, so it follows the font setting only a little.
            val target = size.value * density.density * minOf(density.fontScale, 1.15f)
            fun at(px: Float) = PosterType.poster(with(density) { px.toSp() }, lineHeight).copy(fontFeatureSettings = features)
            var low = 20f
            var high = target
            if (measurer.fits(sample, at(high), width, maxLines)) low = high
            while (high - low > 1f) {
                val mid = (low + high) / 2
                if (measurer.fits(sample, at(mid), width, maxLines)) low = mid else high = mid
            }
            at(low)
        }
        Text(
            text,
            Modifier.tight(lineHeight, style.fontSize),
            color = color,
            style = style,
            maxLines = maxLines,
            onTextLayout = { onLastLine?.invoke(it.getLineRight(it.lineCount - 1)) },
        )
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
    FittedText(
        text, text, size, maxLines, lineHeight, color, modifier.semantics { heading() },
        onLastLine = LocalTitleEnd.current,
    )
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
    lineHeight: Float = .86f,
    features: String? = null,
) {
    val sample = remember(text) { text.replace(Regex("[0-9]"), "0") }
    FittedText(text, sample, size, 1, lineHeight, color, modifier, features)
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
        features = "tnum",
    )
}

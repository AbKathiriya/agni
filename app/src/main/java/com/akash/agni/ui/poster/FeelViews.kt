package com.akash.agni.ui.poster

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.Feel
import com.akash.agni.figure.BodyMap

/** The colors of the body picture: a quiet body, the target in the brand's strongest color, pain in red. */
private class FeelColors(val body: Color, val target: Color, val pain: Color, val onPain: Color)

@Composable
private fun feelColors(): FeelColors = with(PosterColors) {
    if (PosterTheme.colors.dark) FeelColors(Color(0xFF453E82), Genda, Color(0xFFFF8A73), Ink)
    else FeelColors(Lilac, Indigo, Color(0xFFC93A22), White)
}

/**
 * The body with the muscles that work and the places that must not hurt. Its width follows from [height]: a side of
 * the body with nothing to show is left out.
 */
@Composable
fun BodyMapView(feel: Feel, height: Dp, modifier: Modifier = Modifier) {
    val c = feelColors()
    // Marks of a small picture are larger, or they would be dots.
    val map = remember(feel, height) { BodyMap.draw(feel, markScale = if (height < 100.dp) 1.35f else 1f) }
    val paths = remember(map) { map.parts.map { part -> part to Path().also { part.path.into(it) } } }
    val names = remember(feel) { feel.main.joinToString { it.label } }
    Canvas(
        modifier.height(height).width(height * (map.width / map.height)).semantics {
            contentDescription = if (names.isEmpty()) "Body picture" else "Body picture. Target muscles: $names"
            role = Role.Image
        },
    ) {
        withTransform({ scale(size.height / map.height, size.height / map.height, Offset.Zero) }) {
            paths.forEach { (part, path) ->
                val color = when (part.ink) {
                    BodyMap.Ink.BODY -> c.body
                    BodyMap.Ink.MAIN -> c.target
                    BodyMap.Ink.HELP -> c.target.copy(alpha = .45f)
                    BodyMap.Ink.SPOT_EDGE, BodyMap.Ink.CROSS -> c.onPain
                    BodyMap.Ink.SPOT -> c.pain
                }
                if (part.stroke > 0f) drawPath(path, color, style = Stroke(part.stroke, cap = StrokeCap.Round))
                else drawPath(path, color)
            }
        }
    }
}

private fun DrawScope.painMark(c: FeelColors) {
    drawCircle(c.pain)
    val d = size.width * .2f
    val w = size.width * .16f
    drawLine(c.onPain, center - Offset(d, d), center + Offset(d, d), w, StrokeCap.Round)
    drawLine(c.onPain, center + Offset(d, -d), center + Offset(-d, d), w, StrokeCap.Round)
}

/** The two lines beside the large picture of the guide. The mark in front of each is the picture's legend. */
@Composable
fun FeelLines(feel: Feel, modifier: Modifier = Modifier) {
    val c = feelColors()
    val quiet = PosterTheme.colors.onSheetVariant
    @Composable
    fun Line(title: String, text: String, mark: DrawScope.() -> Unit) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.padding(top = 2.dp).size(13.dp)) { mark() }
            Column {
                Text(title, color = quiet, style = PosterType.label)
                Text(text, style = PosterType.strong)
            }
        }
    }
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Line("Feel it here", feel.feel) { drawCircle(c.target) }
        Line("No pain here", feel.noPain) { painMark(c) }
    }
}

/** One line each with a small picture, for the set and the rest: to read at a glance, and low enough for both steppers. */
@Composable
fun FeelRow(feel: Feel, modifier: Modifier = Modifier) {
    val c = feelColors()
    val quiet = PosterTheme.colors.onSheetVariant
    @Composable
    fun Line(title: String, text: String, mark: DrawScope.() -> Unit) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.padding(top = 3.dp).size(13.dp)) { mark() }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = quiet, fontWeight = FontWeight(500))) { append("$title: ") }
                    append(text.replaceFirstChar(Char::lowercase))
                },
                style = PosterType.text(15.sp, 650, 1.2f),
            )
        }
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Line("Feel", feel.feel) { drawCircle(c.target) }
            Line("No pain", feel.noPain) { painMark(c) }
        }
        BodyMapView(feel, 60.dp)
    }
}

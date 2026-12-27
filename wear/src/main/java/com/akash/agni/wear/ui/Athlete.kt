package com.akash.agni.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import com.akash.agni.data.DayKind
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.figure.Figure
import com.akash.agni.figure.FigureColors
import com.akash.agni.figure.PathData
import com.akash.agni.figure.PathSink

internal fun PathData.toPath(): Path = Path().also { path ->
    replay(object : PathSink {
        override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
        override fun quadTo(cx: Float, cy: Float, x: Float, y: Float) = path.quadraticTo(cx, cy, x, y)
        override fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) =
            path.cubicTo(c1x, c1y, c2x, c2y, x, y)
        override fun close() = path.close()
    })
}

/** The exercise and the moment of it that stand for a kind of day; null on a rest day. */
private fun posterMoment(kind: DayKind): Pair<String, Float>? = when (kind) {
    DayKind.LEGS -> "goblet_squat" to 1f
    DayKind.UPPER -> "db_row" to 1f
    DayKind.FULL -> "step_up" to .35f
    DayKind.WALK -> "long_walk" to .25f
    DayKind.REST -> null
}

/**
 * The athlete of the day on the shared figure engine. [floorAt] is where the floor is, as a part of the
 * height; the figure is scaled to fit between [topAt] and the floor.
 */
@Composable
fun Athlete(kind: DayKind, topAt: Float, floorAt: Float, modifier: Modifier = Modifier) {
    val colors = if (kind == DayKind.UPPER) FigureColors.Upper else FigureColors.Default
    val drawn = remember(kind) {
        posterMoment(kind)?.let { (id, t) -> ExercisePoses.motion(id)?.let { Figure.frame(it, t) } }
            ?.map { it.role to it.path }
    } ?: return
    val bounds = remember(drawn) {
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var top = 0f
        drawn.forEach { (_, path) ->
            path.forEachPoint { x, y ->
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
            }
        }
        Triple(left, right, top)
    }
    val paths = remember(drawn) { drawn.map { (role, path) -> role to path.toPath() } }
    Canvas(modifier) {
        val (left, right, top) = bounds
        val floor = size.height * floorAt
        val k = minOf((floor - size.height * topAt) / -top, size.width * .62f / (right - left))
        withTransform({
            translate(size.width / 2 - (left + right) / 2 * k, floor)
            scale(k, k, androidx.compose.ui.geometry.Offset.Zero)
        }) {
            paths.forEach { (role, path) -> drawPath(path, Color(colors.argb(role))) }
        }
    }
}

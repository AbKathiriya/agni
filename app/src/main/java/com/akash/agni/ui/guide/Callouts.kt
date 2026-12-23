package com.akash.agni.ui.guide

import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.akash.agni.figure.Motion
import com.akash.agni.figure.Pose
import com.akash.agni.figure.Vec
import com.akash.agni.figure.ViewBox
import com.akash.agni.figure.mix
import com.akash.agni.figure.pol
import com.akash.agni.ui.poster.PosterType

/** The body part that [cue] talks about first, in [pose]; null when it names none. */
internal fun bodyPoint(cue: String, pose: Pose): Vec? {
    val parts = listOf<Pair<String, () -> Vec?>>(
        "head|neck|chin|eyes|look" to { pol(pose.sh, pose.neck, 10f) },
        "chest" to { mix(pose.hip, pose.sh, .75f) },
        "shoulder" to { pose.sh },
        "back|stomach|belly|brace|core|ribs" to { mix(pose.hip, pose.sh, .45f) },
        "elbow" to { pose.el },
        "hand|wrist|grip|dumbbell|bar|handle" to { pose.ha },
        "hip|glute|buttock|hamstring" to { pose.hip },
        "knee|thigh" to { pose.kn },
        "heel|feet|foot|toe|floor" to { pose.an },
    )
    return parts.mapNotNull { (words, point) ->
        val at = Regex("\\b($words)", RegexOption.IGNORE_CASE).find(cue)?.range?.first ?: return@mapNotNull null
        point()?.let { at to it }
    }.minByOrNull { it.first }?.second
}

/**
 * The cues in a column left of the figure, each at the height of its body part, with a thin line to it. A cue
 * that names no body part has no line. The words stay where they are while the slider moves the figure; only
 * the lines follow.
 */
@Composable
internal fun Callouts(
    cues: List<String>,
    motion: Motion,
    box: ViewBox,
    t: () -> Float,
    figure: @Composable (Modifier) -> Unit,
) {
    val end = remember(motion) { motion.pose(1f) }
    // The right end and middle of each text, and the cue, as laid out.
    var starts by remember { mutableStateOf(emptyList<Pair<Offset, String>>()) }
    var figureArea by remember { mutableStateOf(Offset.Zero to Offset.Zero) }
    val line = LocalContentColor.current.copy(alpha = .55f)
    Layout(
        content = {
            cues.forEach { Text(it, style = PosterType.strong) }
            figure(Modifier)
            Canvas(Modifier) {
                val (origin, size) = figureArea
                val k = minOf(size.x / box.width, size.y / box.height)
                val x0 = origin.x + size.x / 2 - (box.left + box.width / 2) * k
                val y0 = origin.y + size.y - (box.top + box.height) * k
                val pose = motion.pose(t().coerceIn(0f, 1f))
                for ((from, cue) in starts) {
                    val to = bodyPoint(cue, pose) ?: continue
                    val point = Offset(x0 + to.x * k, y0 - to.y * k)
                    drawLine(line, from, point, 1.dp.toPx())
                    drawCircle(line, 3.dp.toPx(), point)
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val column = (width * .45f).toInt()
        val texts = measurables.take(cues.size).map { it.measure(Constraints(maxWidth = column)) }
        val height = maxOf(240.dp.roundToPx(), texts.sumOf { it.height } + gap * (texts.size - 1))
        val figureWidth = width - column - gap
        val picture = measurables[cues.size].measure(Constraints.fixed(figureWidth, height))
        val overlay = measurables[cues.size + 1].measure(Constraints.fixed(width, height))

        val k = minOf(figureWidth / box.width, height / box.height)
        val floor = height - (box.top + box.height) * k
        // Top to bottom as on the body; a cue without a body part goes last.
        val order = cues.indices.sortedBy { i -> bodyPoint(cues[i], end)?.let { floor - it.y * k } ?: Float.MAX_VALUE }
        val y = IntArray(cues.size)
        var top = 0
        for (i in order) {
            val wanted = bodyPoint(cues[i], end)?.let { (floor - it.y * k).toInt() - texts[i].height / 2 } ?: top
            y[i] = maxOf(wanted, top)
            top = y[i] + texts[i].height + gap
        }
        // Pushed below the bottom: move up again.
        var bottom = height
        for (i in order.asReversed()) {
            y[i] = minOf(y[i], bottom - texts[i].height)
            bottom = y[i] - gap
        }
        figureArea = Offset((column + gap).toFloat(), 0f) to Offset(figureWidth.toFloat(), height.toFloat())
        starts = cues.indices.map { i ->
            Offset((texts[i].width + gap / 2).toFloat(), y[i] + texts[i].height / 2f) to cues[i]
        }
        layout(width, height) {
            texts.forEachIndexed { i, text -> text.place(0, y[i]) }
            picture.place(column + gap, 0)
            overlay.place(0, 0)
        }
    }
}

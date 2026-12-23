package com.akash.agni.ui.guide

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.figure.Motion
import com.akash.agni.figure.Pose
import com.akash.agni.figure.ViewBox
import com.akash.agni.ui.poster.FigureView
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.figureBounds
import kotlin.math.abs

private val Wrong = Color(0xFFB3261E)
private val Right = Color(0xFF0E5C5A)

/** The part of the figure's space that [poses] of [motion] fill, with a little air around it. */
internal fun boxAround(motion: Motion, poses: List<Pose>): ViewBox {
    val b = figureBounds(poses, motion.props)
    return ViewBox(b.left - 3f, b.top - 3f, b.width + 6f, b.height + 4f)
}

/** The end of the move that [mistake] happens at: the start or the end pose, whichever is closer to it. */
internal fun rightPoseFor(motion: Motion, mistake: Pose): Pose {
    fun distance(a: Pose): Float {
        val pairs = listOf(a.hip to mistake.hip, a.kn to mistake.kn, a.an to mistake.an, a.sh to mistake.sh)
        return pairs.sumOf { (x, y) -> (abs(x.x - y.x) + abs(x.y - y.y)).toDouble() }.toFloat()
    }
    val start = motion.pose(0f)
    val end = motion.pose(1f)
    return if (distance(start) < distance(end)) start else end
}

/**
 * One still pose. The squat gets the two guide lines of the design: a dashed line at hip height, and with
 * [backColor] the line of the back.
 */
@Composable
internal fun PoseView(
    motion: Motion,
    pose: Pose,
    box: ViewBox,
    description: String,
    modifier: Modifier = Modifier,
    hipLine: Color? = null,
    backColor: Color? = null,
) {
    Box(modifier) {
        FigureView(pose, description, Modifier.fillMaxSize(), still = motion.props, viewBox = box)
        if (hipLine != null || backColor != null) {
            Canvas(Modifier.fillMaxSize()) {
                val k = minOf(size.width / box.width, size.height / box.height)
                val x0 = size.width / 2 - (box.left + box.width / 2) * k
                val y0 = size.height - (box.top + box.height) * k
                if (hipLine != null) {
                    val y = y0 - pose.hip.y * k
                    drawLine(
                        hipLine, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                    )
                }
                if (backColor != null) {
                    drawLine(
                        backColor, Offset(x0 + pose.hip.x * k, y0 - pose.hip.y * k), Offset(x0 + pose.sh.x * k, y0 - pose.sh.y * k),
                        3.dp.toPx(), StrokeCap.Round,
                    )
                }
            }
        }
    }
}

/** Two poses side by side, each named in words, so that color is never the only sign. */
@Composable
private fun SideBySide(
    left: Pair<String, @Composable (Modifier) -> Unit>,
    right: Pair<String, @Composable (Modifier) -> Unit>,
    height: Dp,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((label, figure) in listOf(left, right)) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                figure(Modifier.fillMaxWidth().height(height))
                Text(label, style = PosterType.text(17.sp, 700, 1.2f), textAlign = TextAlign.Center)
            }
        }
    }
}

/** The start and the end of the move next to each other: what shows when nothing may move. */
@Composable
internal fun StartAndEnd(motion: Motion, name: String) {
    val a = motion.pose(if (motion.loops) .25f else 0f)
    val b = motion.pose(if (motion.loops) .75f else 1f)
    val box = boxAround(motion, listOf(a, b))
    SideBySide(
        "Start: ${motion.startLabel}" to { m -> PoseView(motion, a, box, "$name, start", m) },
        "End: ${motion.endLabel}" to { m -> PoseView(motion, b, box, "$name, end", m) },
        190.dp,
    )
}

/** The right posture beside the wrong one. */
@Composable
internal fun RightAndWrong(motion: Motion, exerciseId: String, index: Int) {
    val mistake = motion.mistakes[index.coerceIn(0, motion.mistakes.lastIndex)]
    val right = rightPoseFor(motion, mistake.pose)
    val box = boxAround(motion, listOf(right, mistake.pose))
    val lines = exerciseId == "goblet_squat"
    SideBySide(
        "Do this" to { m ->
            PoseView(motion, right, box, "Right posture", m, backColor = Right.takeIf { lines })
        },
        "Not this: ${mistake.label.replaceFirstChar(Char::lowercase)}" to { m ->
            PoseView(motion, mistake.pose, box, "Wrong posture: ${mistake.label}", m, backColor = Wrong.takeIf { lines })
        },
        190.dp,
    )
}

/** The hip height line of the squat, in the field's text color. */
internal val HipLineColor = PosterColors.Ink

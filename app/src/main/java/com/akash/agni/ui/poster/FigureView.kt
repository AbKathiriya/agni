package com.akash.agni.ui.poster

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.akash.agni.data.DayKind
import com.akash.agni.figure.Figure
import com.akash.agni.figure.FigureColors
import com.akash.agni.figure.Glyph
import com.akash.agni.figure.Motion
import com.akash.agni.figure.PathData
import com.akash.agni.figure.PathSink
import com.akash.agni.figure.Pose
import com.akash.agni.figure.Prop
import com.akash.agni.figure.Scene
import com.akash.agni.figure.ViewBox

private val StandardBox = ViewBox(-55f, -112f, 110f, 118f)

internal fun PathData.into(path: Path) = replay(object : PathSink {
    override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
    override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
    override fun quadTo(cx: Float, cy: Float, x: Float, y: Float) = path.quadraticTo(cx, cy, x, y)
    override fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) =
        path.cubicTo(c1x, c1y, c2x, c2y, x, y)
    override fun close() = path.close()
})

/** Draws figure frames and keeps the scene and the Compose paths from one frame to the next. */
internal class FigurePainter {
    private val scene = Scene()
    private val paths = ArrayList<Path>(64)
    private var pose: Pose? = null
    private var still: List<Prop>? = null
    private val seam = Stroke(.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    private fun update(next: Pose, props: List<Prop>) {
        if (next === pose && props === still) return
        pose = next
        still = props
        Figure.draw(next, scene, props)
        scene.shapes.forEachIndexed { i, shape ->
            if (i == paths.size) paths.add(Path())
            paths[i].rewind()
            shape.path.into(paths[i])
        }
    }

    /** Draws with the figure's floor point (0, 0) at ([x], [y]) and [k] pixels for one unit. */
    fun DrawScope.paint(next: Pose, props: List<Prop>, colors: FigureColors, x: Float, y: Float, k: Float, mirror: Boolean) {
        update(next, props)
        withTransform({
            translate(x, y)
            scale(if (mirror) -k else k, k, androidx.compose.ui.geometry.Offset.Zero)
        }) {
            val shapes = scene.shapes
            for (i in shapes.indices) {
                val role = shapes[i].role
                val color = Color(colors.argb(role))
                drawPath(paths[i], color)
                if (role.outline > 0f) drawPath(paths[i], color, style = seam)
            }
        }
    }
}

/** The area that [poses] with [still] equipment cover, in figure units, y down. */
internal fun figureBounds(poses: List<Pose>, still: List<Prop> = emptyList()): ViewBox {
    var left = Float.MAX_VALUE
    var top = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    var bottom = -Float.MAX_VALUE
    val scene = Scene()
    for (pose in poses) {
        Figure.draw(pose, scene, still)
        for (shape in scene.shapes) shape.path.forEachPoint { x, y ->
            left = minOf(left, x)
            right = maxOf(right, x)
            top = minOf(top, y)
            bottom = maxOf(bottom, y)
        }
    }
    return ViewBox(left, top, right - left, bottom - top)
}

/** The left edge (right when [mirror]ed, as a left edge) of everything of [pose] above [below], y down. */
internal fun upperEdge(pose: Pose, below: Float, mirror: Boolean): Float {
    var edge = Float.MAX_VALUE
    val scene = Scene()
    Figure.draw(pose, scene)
    for (shape in scene.shapes) shape.path.forEachPoint { x, y ->
        if (y < below) edge = minOf(edge, if (mirror) -x else x)
    }
    return if (edge == Float.MAX_VALUE) 0f else edge
}

private fun Modifier.describe(text: String?) =
    if (text == null) this else semantics {
        contentDescription = text
        role = SemanticsRole.Image
    }

private fun DrawScope.paintInBox(
    painter: FigurePainter, pose: Pose, still: List<Prop>, colors: FigureColors, box: ViewBox, mirror: Boolean,
) {
    val k = minOf(size.width / box.width, size.height / box.height)
    val centre = box.left + box.width / 2
    val x = size.width / 2 + (if (mirror) centre else -centre) * k
    val y = size.height - (box.top + box.height) * k
    with(painter) { paint(pose, still, colors, x, y, k, mirror) }
}

/**
 * A still athlete, scaled to fit [viewBox] into the component, standing on its bottom edge.
 *
 * `FigureView(PosterPoses.stand, "A man standing", Modifier.size(160.dp))`
 */
@Composable
fun FigureView(
    pose: Pose,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    colors: FigureColors = PosterTheme.figureColors,
    still: List<Prop> = emptyList(),
    viewBox: ViewBox = StandardBox,
    mirror: Boolean = false,
) {
    val painter = remember { FigurePainter() }
    Canvas(modifier.describe(contentDescription)) { paintInBox(painter, pose, still, colors, viewBox, mirror) }
}

/**
 * One moment of [motion], for a slider: [t] is read while drawing, so dragging does not recompose.
 * Draws [fallback] when there is no motion for the exercise.
 *
 * `FigureView(ExercisePoses.motion(id), "Side view of the squat", t = { slider }, modifier = Modifier.size(200.dp))`
 */
@Composable
fun FigureView(
    motion: Motion?,
    contentDescription: String?,
    t: () -> Float,
    modifier: Modifier = Modifier,
    colors: FigureColors = PosterTheme.figureColors,
    mirror: Boolean = false,
    fallback: Pose = PosterPoses.stand,
) {
    val painter = remember(motion) { FigurePainter() }
    Canvas(modifier.describe(contentDescription)) {
        val pose = motion?.pose?.invoke(t().coerceIn(0f, 1f)) ?: fallback
        paintInBox(painter, pose, motion?.props.orEmptyProps(), colors, motion?.viewBox ?: StandardBox, mirror)
    }
}

private val NoProps = emptyList<Prop>()
private fun List<Prop>?.orEmptyProps() = this ?: NoProps

/**
 * [motion] played again and again at a natural pace. It holds still when [playing] is false or animations are
 * off on the phone. [periodMillis] is one full cycle; null picks a normal pace.
 *
 * `FigureView(ExercisePoses.motion("goblet_squat"), "Goblet squat", Modifier.size(200.dp))`
 */
@Composable
fun FigureView(
    motion: Motion?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    colors: FigureColors = PosterTheme.figureColors,
    playing: Boolean = true,
    mirror: Boolean = false,
    periodMillis: Int? = null,
    fallback: Pose = PosterPoses.stand,
) {
    val t = rememberMotionTime(motion, playing, periodMillis)
    FigureView(motion, contentDescription, { t.floatValue }, modifier, colors, mirror, fallback)
}

/** The t of a playing [motion]. Held at a telling position when nothing may move. */
@Composable
internal fun rememberMotionTime(motion: Motion?, playing: Boolean, periodMillis: Int? = null): FloatState {
    val reduced = rememberReducedMotion()
    val loops = motion?.loops == true
    val rest = if (loops) .25f else 1f
    val t = remember(motion) { mutableFloatStateOf(rest) }
    LaunchedEffect(motion, playing, reduced, periodMillis) {
        if (motion == null || !playing || reduced) {
            t.floatValue = rest
            return@LaunchedEffect
        }
        val period = periodMillis ?: if (loops) 1200 else 4200
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val phase = ((now - start) / 1_000_000 % period) / period.toFloat()
                t.floatValue = if (loops) phase else repPosition(phase)
            }
        }
    }
    return t
}

/** A rep over one cycle: go (45%), hold (10%), come back (35%), hold (10%), with soft starts and stops. */
private fun repPosition(phase: Float): Float {
    fun ease(x: Float) = x * x * (3 - 2 * x)
    return when {
        phase < .45f -> ease(phase / .45f)
        phase < .55f -> 1f
        phase < .90f -> 1f - ease((phase - .55f) / .35f)
        else -> 0f
    }
}

/**
 * The one-color stick figure of [pose], scaled to fit [viewBox] into the component.
 *
 * `GlyphView(PosterPoses.walk, PosterColors.Ink, Modifier.size(34.dp), PosterPoses.glyphBox(DayKind.WALK))`
 */
@Composable
fun GlyphView(
    pose: Pose,
    color: Color,
    modifier: Modifier = Modifier,
    viewBox: ViewBox = StandardBox,
    contentDescription: String? = null,
) {
    val glyph = remember(pose) {
        val stick = Glyph.draw(pose)
        Triple(stick, Path().also { stick.limbs.into(it) }, Path().also { stick.weights.into(it) })
    }
    Canvas(modifier.describe(contentDescription)) {
        val (stick, limbs, weights) = glyph
        val k = minOf(size.width / viewBox.width, size.height / viewBox.height)
        withTransform({
            translate(
                (size.width - viewBox.width * k) / 2 - viewBox.left * k,
                (size.height - viewBox.height * k) / 2 - viewBox.top * k,
            )
            scale(k, k, androidx.compose.ui.geometry.Offset.Zero)
        }) {
            drawPath(limbs, color, style = Stroke(stick.limbWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(color, stick.headRadius, androidx.compose.ui.geometry.Offset(stick.headX, stick.headY))
            drawPath(weights, color, style = Stroke(stick.weightWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** The stick figure of a kind of day. `DayGlyph(DayKind.LEGS, PosterColors.Ink, Modifier.size(34.dp))` */
@Composable
fun DayGlyph(kind: DayKind, color: Color, modifier: Modifier = Modifier) =
    GlyphView(PosterPoses.of(kind), color, modifier, PosterPoses.glyphBox(kind))

package com.akash.agni.form

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/** A point with y going **up**, which makes "above" and "below" read normally in the rules. */
data class P(val x: Float, val y: Float) {
    fun dist(o: P): Float = sqrt((x - o.x) * (x - o.x) + (y - o.y) * (y - o.y))
}

internal const val STEP_MS = 50L
/** Longer than this without seeing a point, and it is unknown instead of filled in. */
private const val GAP_MS = 1200L

internal fun median(v: List<Float>): Float {
    if (v.isEmpty()) return Float.NaN
    val s = v.sorted()
    return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
}

/** The interior angle at [b], 180 for a straight line. */
internal fun joint(a: P, b: P, c: P): Float {
    val d = a.dist(b) * c.dist(b)
    if (d == 0f) return 180f
    val cos = ((a.x - b.x) * (c.x - b.x) + (a.y - b.y) * (c.y - b.y)) / d
    return Math.toDegrees(acos(cos.coerceIn(-1f, 1f).toDouble())).toFloat()
}

/** How far the line from [from] to [to] leans from upright, 0 to 180, positive toward [dir] (+1 or -1). */
internal fun lean(from: P, to: P, dir: Float): Float =
    Math.toDegrees(atan2((dir * (to.x - from.x)).toDouble(), (to.y - from.y).toDouble())).toFloat()

/**
 * The near side of the body on an even time grid: short gaps filled, single wild points removed by a
 * median, then lightly averaged. A null point was not seen for too long.
 */
internal class Series(frames: List<BodyFrame>, val left: Boolean) {
    private val start = frames.firstOrNull()?.timeMs ?: 0L
    val size: Int = if (frames.isEmpty()) 0 else ((frames.last().timeMs - start) / STEP_MS).toInt() + 1
    private val cache = HashMap<Int, Array<P?>>()
    private val source = frames

    fun time(i: Int): Long = start + i * STEP_MS
    fun index(timeMs: Long): Int = ((timeMs - start) / STEP_MS).toInt().coerceIn(0, maxOf(0, size - 1))

    /** [joint] is the left side's number; the near side is picked here. */
    operator fun get(joint: Int): Array<P?> = cache.getOrPut(joint) {
        val n = if (left || joint == Joints.NOSE) joint else joint + 1
        val seen = source.filter { !it.empty && it.points[n].seen >= Joints.SEEN }
        val raw = arrayOfNulls<P>(size)
        var k = 0
        for (i in 0 until size) {
            val t = time(i)
            while (k < seen.size && seen[k].timeMs < t) k++
            val after = seen.getOrNull(k)
            val before = seen.getOrNull(k - 1)
            raw[i] = when {
                after != null && after.timeMs == t -> after.at(n)
                before != null && after != null && after.timeMs - before.timeMs <= GAP_MS -> {
                    val f = (t - before.timeMs).toFloat() / (after.timeMs - before.timeMs)
                    val a = before.at(n)
                    val b = after.at(n)
                    P(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
                }
                else -> null
            }
        }
        smooth(smooth(raw, 2) { median(it) }, 2) { it.sum() / it.size }
    }

    private fun BodyFrame.at(n: Int) = P(points[n].x, 1f - points[n].y)

    private fun smooth(v: Array<P?>, half: Int, f: (List<Float>) -> Float): Array<P?> = Array(v.size) { i ->
        if (v[i] == null) return@Array null
        val xs = ArrayList<Float>(half * 2 + 1)
        val ys = ArrayList<Float>(half * 2 + 1)
        for (j in maxOf(0, i - half)..minOf(v.size - 1, i + half)) v[j]?.let { xs.add(it.x); ys.add(it.y) }
        P(f(xs), f(ys))
    }
}

/** The side of the body that the camera sees best, judged on the points that this move needs. */
internal fun nearSideIsLeft(frames: List<BodyFrame>, move: Move): Boolean {
    var l = 0f
    var r = 0f
    for (f in frames) if (!f.empty) for (j in move.needs) {
        l += f.points[j].seen
        r += f.points[j + 1].seen
    }
    return l >= r
}

/** What one frame shows of the points that a move needs. */
internal enum class View { NOBODY, HIDDEN, CUT_OFF, FINE }

internal fun view(f: BodyFrame, move: Move, left: Boolean): View {
    if (f.empty) return View.NOBODY
    var hidden = false
    for (j in move.needs) {
        val p = f.points[if (left) j else j + 1]
        if (p.x < EDGE || p.x > f.width - EDGE || p.y < EDGE || p.y > 1f - EDGE) return View.CUT_OFF
        if (p.seen < Joints.SEEN) hidden = true
    }
    return if (hidden) View.HIDDEN else View.FINE
}

private const val EDGE = .005f

/**
 * Shoulder width over torso length: near 0 from the side, about 0.7 from the front. Null when the
 * picture does not show it.
 */
internal fun shoulderTurn(f: BodyFrame): Float? {
    if (f.empty) return null
    val l = f.points[Joints.SHOULDER]
    val r = f.points[Joints.SHOULDER + 1]
    val hl = f.points[Joints.HIP]
    val hr = f.points[Joints.HIP + 1]
    val hip = if (hl.seen >= hr.seen) hl else hr
    val sh = if (hl.seen >= hr.seen) l else r
    val torso = P(sh.x, sh.y).dist(P(hip.x, hip.y))
    if (torso < .02f || hip.seen < Joints.SEEN) return null
    return abs(P(l.x, l.y).dist(P(r.x, r.y))) / torso
}

/** Above this turn the angles in the picture are no longer the body's angles. */
internal const val MAX_TURN = .5f

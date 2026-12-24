package com.akash.agni.form

import kotlin.math.abs
import kotlin.math.atan2

enum class CantTell(val title: String, val detail: String) {
    NOBODY("I could not see you.", "Check that the camera points at you and that the room is light."),
    HIDDEN("I could not see enough.", "Part of you was hidden or too dark. Show your whole side, with nothing in front of you."),
    CUT_OFF("You were cut off.", "Move the phone back until your whole body is in the picture."),
    NOT_SIDE_ON("Turn side-on.", "The camera must see you from the side, not from the front or back."),
    NO_REPS("I counted no reps.", "Do full reps with your feet in one place, about 2.5 m from the phone."),
}

/** Lines of the near side at one moment, in picture units with y up, for the drawing on the result. */
data class Stick(val shoulder: P?, val elbow: P?, val wrist: P?, val hip: P?, val knee: P?, val ankle: P?, val toe: P?)

/**
 * One rep. [peakMs] is its far end (the bottom of a squat, the top of a press). The numbers are degrees
 * except [height], which is in torso lengths; [failed] lists the checks that this rep did not pass.
 */
data class Rep(
    val number: Int,
    val startMs: Long,
    val peakMs: Long,
    val endMs: Long,
    val knee: Float,
    val lean: Float,
    val bodyBend: Float,
    val heelRise: Float,
    val height: Float,
    val failed: Set<Check>,
    val stick: Stick,
)

/** A check that failed in at least half of the reps, or passed. [reps] are the rep numbers that failed it. */
data class Finding(val check: Check, val reps: List<Int>)

data class Analysis(
    val move: Move,
    /** Set when the pictures do not allow a judgement. Then there are no findings. */
    val cantTell: CantTell? = null,
    val reps: List<Rep> = emptyList(),
    val holdSeconds: Int = 0,
    val fixes: List<Finding> = emptyList(),
    val good: Finding? = null,
    /** A rep is under way now (for the live view), or the plank is being held. */
    val moving: Boolean = false,
    /** When the last rep or the hold ended. */
    val lastEndMs: Long? = null,
    /** The drawing for a hold. */
    val holdStick: Stick? = null,
) {
    val count: Int get() = if (move.hold) holdSeconds else reps.size
}

/**
 * Reads a recording of 33 body points from the side. It counts reps and reports only large faults: the
 * angles of a phone camera are wrong by about 6 to 14 degrees, so every limit here is at least 15 degrees
 * away from good form, and a fault must show in half of the reps (two at least).
 */
object FormAnalyzer {
    // Limits of a large fault, in degrees or torso lengths.
    const val SQUAT_KNEE_MAX = 110f // good goblet squats bend to about 60 to 90
    const val SQUAT_LEAN_MAX = 47f // good: about 30
    const val HEEL_RISE_MAX = 16f // good: 0
    const val RDL_KNEE_MIN = 115f // good: about 140
    const val SPLIT_KNEE_MAX = 112f // good: about 90
    const val SPLIT_LEAN_MAX = 28f // good: about 5
    const val PUSH_HEIGHT_MAX = .70f // shoulders over hands at the bottom; good: about .35
    const val SAG_MAX = 17f // good: 0
    const val PIKE_MAX = 22f // a little high is common and harmless
    const val PRESS_HEIGHT_MIN = .72f // hands over shoulders at the top; good: about 1
    const val BACK_LEAN_MAX = 15f // degrees behind upright; good: 0 to 5

    fun analyze(move: Move, frames: List<BodyFrame>): Analysis {
        if (frames.count { !it.empty } < 5) return Analysis(move, CantTell.NOBODY)
        val left = nearSideIsLeft(frames, move)
        val series = Series(frames, left)
        val body = Body(series)
        val result = if (move.hold) hold(move, body) else reps(move, body)

        // Judge the picture on the part that matters: from the first rep to the last one.
        val from = if (move.hold) result.reps.firstOrNull()?.startMs else result.reps.firstOrNull()?.startMs
        val to = result.reps.lastOrNull()?.endMs
        val window = if (from == null || to == null) frames else frames.filter { it.timeMs in from..to }
        cantTell(move, window, left)?.let { return Analysis(move, it, moving = result.moving) }
        if (move.hold) {
            return if (result.holdSeconds < MIN_HOLD_S) Analysis(move, CantTell.NO_REPS, moving = result.moving) else result.copy(reps = emptyList())
        }
        return if (result.reps.isEmpty()) result.copy(cantTell = CantTell.NO_REPS) else judge(result)
    }

    private fun cantTell(move: Move, frames: List<BodyFrame>, left: Boolean): CantTell? {
        if (frames.isEmpty()) return CantTell.NOBODY
        val views = frames.map { view(it, move, left) }
        val bad = views.count { it != View.FINE }
        if (bad > frames.size * .3f) {
            return when {
                views.count { it == View.NOBODY } * 2 > bad -> CantTell.NOBODY
                views.count { it == View.CUT_OFF } * 2 > bad -> CantTell.CUT_OFF
                else -> CantTell.HIDDEN
            }
        }
        val turn = median(frames.mapNotNull(::shoulderTurn))
        return if (turn > MAX_TURN) CantTell.NOT_SIDE_ON else null
    }

    private fun judge(a: Analysis): Analysis {
        val n = a.reps.size
        val findings = a.move.checks.map { c -> Finding(c, a.reps.filter { c in it.failed }.map { it.number }) }
        val fixes = findings.filter { it.reps.size >= 2 && it.reps.size * 2 >= n }
            .sortedByDescending { it.reps.size }.take(2)
        // Praise only what held in most reps, and never the other half of a fault (hips low and high).
        val good = findings.firstOrNull { f ->
            f.reps.size * 4 <= n && fixes.none { it.check.title == f.check.title }
        }
        return a.copy(fixes = fixes, good = good)
    }

    // ---------- reps ----------

    private fun reps(move: Move, b: Body): Analysis {
        val signal = FloatArray(b.size) { b.signal(move, it) }
        val found = zigzag(signal, amplitude(move))
        val reps = ArrayList<Rep>()
        val spans = found.first.filter { b.plausible(move, it) }
        val heelBase = b.restingFoot(spans)
        for (s in spans) reps.add(b.rep(move, reps.size + 1, s, heelBase))
        return Analysis(move, reps = reps, moving = found.second, lastEndMs = reps.lastOrNull()?.endMs)
    }

    private fun amplitude(move: Move) = when (move) {
        Move.GOBLET_SQUAT -> 35f
        Move.RDL -> 28f
        Move.SPLIT_SQUAT -> 18f
        Move.PUSH_UP -> .18f
        Move.SHOULDER_PRESS -> .22f
        Move.PLANK -> 0f
    }

    internal class Span(val start: Int, val peak: Int, val end: Int)

    /**
     * Reps of a signal that rises into a rep and falls back: a rep needs a rise of [amp] and a return of
     * most of the way. Also says whether a rise is under way at the end.
     */
    internal fun zigzag(s: FloatArray, amp: Float): Pair<List<Span>, Boolean> {
        val out = ArrayList<Span>()
        var inside = false
        var low = Float.MAX_VALUE
        var lowAt = 0
        var high = 0f
        var highAt = 0
        var unknown = 0
        for (i in s.indices) {
            val v = s[i]
            if (v.isNaN()) {
                if (++unknown * STEP_MS > 1500) {
                    inside = false
                    low = Float.MAX_VALUE
                }
                continue
            }
            unknown = 0
            if (!inside) {
                if (v < low) {
                    low = v
                    lowAt = i
                } else if (v - low < amp * .2f) {
                    lowAt = i // still at rest: the rep starts later
                }
                if (v - low >= amp) {
                    inside = true
                    high = v
                    highAt = i
                }
            } else {
                if (v > high) {
                    high = v
                    highAt = i
                }
                if (high - v >= maxOf(amp * .8f, (high - low) * .65f)) {
                    out.add(Span(lowAt, highAt, i))
                    inside = false
                    low = v
                    lowAt = i
                }
            }
        }
        return out to inside
    }

    // ---------- plank ----------

    private const val MIN_HOLD_S = 3
    /** Knee height over shoulder height, both from the elbows: about .07 on the knees, .6 on the toes. */
    private const val KNEE_CLEAR = .2f

    private fun hold(move: Move, b: Body): Analysis {
        // The longest stretch in the plank position; breaks of up to a second do not end it.
        var best = IntRange.EMPTY
        var from = -1
        var last = -1
        for (i in 0 until b.size) {
            if (!b.planking(i)) continue
            if (from < 0 || (i - last) * STEP_MS > 1000) from = i
            last = i
            if (best.isEmpty() || last - from > best.last - best.first) best = from..last
        }
        if (best.isEmpty()) return Analysis(move)
        val seconds = ((best.last - best.first) * STEP_MS / 1000).toInt()
        val bends = best.map { it to b.bend(it) }.filter { !it.second.isNaN() }
        fun found(check: Check, fails: (Float) -> Boolean): Finding {
            val n = bends.count { fails(it.second) }
            return Finding(check, if (n * 2 >= bends.size && bends.isNotEmpty()) listOf(1) else emptyList())
        }
        val all = listOf(found(Check.PLANK_SAG) { it > SAG_MAX }, found(Check.PLANK_PIKE) { it < -PIKE_MAX })
        val fixes = all.filter { it.reps.isNotEmpty() }
        val mid = (best.first + best.last) / 2
        val span = Rep(1, b.series.time(best.first), b.series.time(mid), b.series.time(best.last), 180f, 90f, 0f, 0f, 0f, emptySet(), b.stick(mid))
        return Analysis(
            move, reps = listOf(span), holdSeconds = seconds, fixes = fixes,
            good = if (fixes.isEmpty()) all.first() else null,
            moving = (b.size - 1 - best.last) * STEP_MS <= 1000,
            lastEndMs = span.endMs, holdStick = span.stick,
        )
    }

    /** The measures of the near side, step by step. */
    private class Body(val series: Series) {
        val size = series.size
        private val sh = series[Joints.SHOULDER]
        private val hip = series[Joints.HIP]
        private val knee = series[Joints.KNEE]
        private val ankle = series[Joints.ANKLE]
        private val elbow = series[Joints.ELBOW]
        private val wrist = series[Joints.WRIST]
        private val heel = series[Joints.HEEL]
        private val toe = series[Joints.TOE]
        private val ear = series[Joints.EAR]
        private val nose = series[Joints.NOSE]

        /** Which way you face, +1 to the right of the picture: from the nose and ear, else from the foot. */
        private val dir: Float = run {
            fun side(a: Array<P?>, b: Array<P?>) = median((0 until size).mapNotNull { i -> a[i]?.let { p -> b[i]?.let { p.x - it.x } } })
            val face = side(nose, ear)
            val value = if (face.isNaN() || abs(face) < .005f) side(toe, heel) else face
            if (value < 0) -1f else 1f
        }

        /** The usual torso length in this recording: the unit for all distances. */
        private val torso: Float = median((0 until size).mapNotNull { i -> sh[i]?.let { s -> hip[i]?.let { s.dist(it) } } })
            .let { if (it.isNaN() || it < .01f) 1f else it }

        fun knee(i: Int): Float = three(hip[i], knee[i], ankle[i]) { a, b, c -> joint(a, b, c) }

        /** Forward lean of the back from upright; negative is leaning back. */
        fun lean(i: Int): Float {
            val a = hip[i] ?: return Float.NaN
            val b = sh[i] ?: return Float.NaN
            return lean(a, b, dir)
        }

        /** How far the hips are out of the line from shoulders to ankles: + is sagging, - is high. */
        fun bend(i: Int): Float = three(sh[i], hip[i], ankle[i]) { s, h, a ->
            if (abs(a.x - s.x) < .01f) return@three Float.NaN
            val line = s.y + (a.y - s.y) * (h.x - s.x) / (a.x - s.x)
            val off = 180f - joint(s, h, a)
            if (h.y < line) off else -off
        }

        private inline fun three(a: P?, b: P?, c: P?, f: (P, P, P) -> Float): Float =
            if (a == null || b == null || c == null) Float.NaN else f(a, b, c)

        /** Hands above shoulders (press), or shoulders above hands (push-up), in torso lengths. */
        private fun rise(low: Array<P?>, high: Array<P?>, i: Int): Float {
            val a = low[i] ?: return Float.NaN
            val b = high[i] ?: return Float.NaN
            return (b.y - a.y) / torso
        }

        fun signal(move: Move, i: Int): Float = when (move) {
            Move.GOBLET_SQUAT, Move.SPLIT_SQUAT -> 180f - knee(i)
            Move.RDL -> abs(lean(i))
            // Only while the body is near level: getting down to the floor is not a rep.
            Move.PUSH_UP -> if (abs(lean(i)) in 45f..135f) -rise(wrist, sh, i) else Float.NaN
            Move.SHOULDER_PRESS -> rise(sh, wrist, i)
            Move.PLANK -> Float.NaN
        }

        /** Rejects movements that only look like reps, such as walking to the phone. */
        fun plausible(move: Move, s: Span): Boolean {
            if ((s.end - s.start) * STEP_MS < 600) return false
            fun still(p: Array<P?>): Boolean {
                val xs = (s.start..s.end).mapNotNull { p[it]?.x }
                return xs.isEmpty() || xs.max() - xs.min() < torso * .55f
            }
            fun drop(): Boolean {
                val a = hip[s.start] ?: return false
                val b = hip[s.peak] ?: return false
                return (a.y - b.y) / torso > .08f
            }
            return when (move) {
                Move.GOBLET_SQUAT, Move.SPLIT_SQUAT -> still(ankle) && drop()
                Move.RDL -> still(ankle)
                Move.PUSH_UP -> still(wrist)
                // The hands must finish above the head's height, or it was not a press.
                Move.SHOULDER_PRESS -> still(hip) && rise(sh, wrist, s.peak) > .4f
                Move.PLANK -> false
            }
        }

        private fun footRise(i: Int): Float {
            val h = heel[i] ?: return Float.NaN
            val t = toe[i] ?: return Float.NaN
            return Math.toDegrees(atan2((h.y - t.y).toDouble(), abs(t.x - h.x).toDouble())).toFloat()
        }

        /** How the foot points while standing, taken before every rep, so that one rest decides nothing. */
        fun restingFoot(spans: List<Span>): Float =
            median(spans.flatMap { s -> (maxOf(0, s.start - 8)..s.start).map(::footRise) }.filter { !it.isNaN() })

        fun rep(move: Move, number: Int, s: Span, heelBase: Float): Rep {
            // A few steps around the far end, so that one noisy moment decides nothing.
            val around = maxOf(s.start, s.peak - 4)..minOf(s.end, s.peak + 4)
            fun at(f: (Int) -> Float) = median(around.map(f).filter { !it.isNaN() })
            val k = at(::knee)
            val l = at(::lean)
            val bend = at(::bend)
            val heels = median((maxOf(s.start, s.peak - 8)..minOf(s.end, s.peak + 8)).map(::footRise).filter { !it.isNaN() }) - heelBase
            val height = when (move) {
                Move.PUSH_UP -> at { rise(wrist, sh, it) }
                Move.SHOULDER_PRESS -> at { rise(sh, wrist, it) }
                else -> 0f
            }
            // An unknown number (NaN) fails no check, because every comparison with it is false.
            val failed = move.checks.filter { c ->
                when (c) {
                    Check.SQUAT_DEPTH -> k > SQUAT_KNEE_MAX
                    Check.SQUAT_CHEST -> l > SQUAT_LEAN_MAX
                    Check.SQUAT_HEELS -> heels > HEEL_RISE_MAX
                    Check.RDL_KNEES -> k < RDL_KNEE_MIN
                    Check.SPLIT_DEPTH -> k > SPLIT_KNEE_MAX
                    Check.SPLIT_CHEST -> l > SPLIT_LEAN_MAX
                    Check.PUSH_DEPTH -> height > PUSH_HEIGHT_MAX
                    // Checked over the whole rep: hips often drop on the way, not only at the bottom.
                    Check.PUSH_SAG -> share(s, ::bend) { it > SAG_MAX }
                    Check.PUSH_PIKE -> share(s, ::bend) { it < -PIKE_MAX }
                    Check.PRESS_HEIGHT -> height < PRESS_HEIGHT_MIN
                    Check.PRESS_BACK -> l < -BACK_LEAN_MAX
                    Check.PLANK_SAG, Check.PLANK_PIKE -> false
                }
            }.toSet()
            return Rep(
                number, series.time(s.start), series.time(s.peak), series.time(s.end),
                k, l, bend, heels, height, failed, stick(s.peak),
            )
        }

        private inline fun share(s: Span, f: (Int) -> Float, fails: (Float) -> Boolean): Boolean {
            val v = (s.start..s.end).map(f).filter { !it.isNaN() }
            return v.isNotEmpty() && v.count(fails) * 2 >= v.size
        }

        fun planking(i: Int): Boolean {
            val l = abs(lean(i))
            val s = sh[i] ?: return false
            val e = elbow[i] ?: return false
            val k = knee[i] ?: return false
            // Level body, straight enough legs, the shoulders held above the elbows and the knees off the floor.
            val up = s.y - e.y
            return l in 55f..135f && knee(i) > 135f && up / torso > .25f && (k.y - e.y) / up > KNEE_CLEAR
        }

        fun stick(i: Int) = Stick(sh[i], elbow[i], wrist[i], hip[i], knee[i], ankle[i], toe[i])
    }
}

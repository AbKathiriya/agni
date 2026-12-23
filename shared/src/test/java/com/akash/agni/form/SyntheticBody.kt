package com.akash.agni.form

import com.akash.agni.figure.Pose
import com.akash.agni.figure.Vec
import com.akash.agni.figure.pol
import java.util.Random

/** Turns poses of the app's own figure into the 33 points a camera would report, with its errors. */
class Camera(
    seed: Int,
    val fps: Int = 30,
    /** Scatter of each point per frame, in figure units (the athlete is 100 tall). 1 gives about 4 degrees. */
    val noise: Float = 1f,
    val mirrored: Boolean = false,
    /** Picture width over height. */
    val width: Float = .75f,
) {
    val random = Random(seed.toLong())
    /** Each point is also off by a fixed amount for the whole recording, as real detectors are. */
    private val bias = Array(Joints.COUNT) { gauss(.6f) to gauss(.6f) }
    private val rightNear = random.nextBoolean()

    private fun gauss(s: Float) = (random.nextGaussian() * s).toFloat()

    /** Joint number of the left side to the position in figure units, both sides. */
    private fun body(p: Pose): Map<Int, Pair<Vec, Vec>> {
        val farHip = p.farLeg?.hip ?: (p.hip + Vec(1f, 0f))
        val farSh = p.farArm?.sh ?: (p.sh + Vec(1f, 0f))
        val el = p.el ?: (p.sh + Vec(0f, -16f))
        val ha = p.ha ?: (p.sh + Vec(0f, -30f))
        val head = pol(pol(p.sh, p.neck, 4.2f), p.tilt, 8.4f)
        fun foot(an: Vec, dir: Float, u: Float) = pol(pol(an, dir, u), dir + 90f, 4f)
        val kn2 = p.farLeg?.kn ?: p.kn
        val an2 = p.farLeg?.an ?: p.an
        val foot2 = p.farLeg?.foot ?: p.foot
        return mapOf(
            Joints.EAR to (pol(head, p.tilt + 270f, 1.3f) to pol(head, p.tilt + 270f, 1.3f)),
            Joints.SHOULDER to (p.sh to farSh),
            Joints.ELBOW to (el to (p.farArm?.el ?: el)),
            Joints.WRIST to (ha to (p.farArm?.ha ?: ha)),
            Joints.HIP to (p.hip to farHip),
            Joints.KNEE to (p.kn to kn2),
            Joints.ANKLE to (p.an to an2),
            Joints.HEEL to (foot(p.an, p.foot, -4f) to foot(an2, foot2, -4f)),
            Joints.TOE to (foot(p.an, p.foot, 9f) to foot(an2, foot2, 9f)),
            Joints.NOSE to (pol(head, p.tilt + 90f, 5.5f) to pol(head, p.tilt + 90f, 5.5f)),
        )
    }

    /** One frame. [hidden] points (left numbers, both sides) are reported as guesses with low confidence. */
    fun frame(p: Pose, timeMs: Long, hidden: Set<Int> = emptySet(), shift: Vec = Vec(0f, 0f), scale: Float = 1f): BodyFrame {
        val points = Array(Joints.COUNT) { Pt(0f, 0f, 0f) }
        fun put(n: Int, v: Vec, seen: Float, lost: Boolean) {
            // 150 figure units are the picture's height, and the floor is at 85% of it.
            val dx = v.x * scale + shift.x + gauss(noise) + bias[n].first + if (lost) gauss(12f) else 0f
            val dy = v.y * scale + shift.y + gauss(noise) + bias[n].second + if (lost) gauss(12f) else 0f
            val x = width / 2 + (if (mirrored) -dx else dx) / 150f
            points[n] = Pt(x, .85f - dy / 150f, if (lost) .1f else seen)
        }
        for ((joint, sides) in body(p)) {
            val lost = joint in hidden
            if (joint == Joints.NOSE) {
                put(Joints.NOSE, sides.first, .9f, lost)
            } else {
                // The figure's near side is the camera's near side; which of left or right that is varies.
                put(if (rightNear) joint + 1 else joint, sides.first, .95f, lost)
                put(if (rightNear) joint else joint + 1, sides.second, .7f, lost)
            }
        }
        return BodyFrame(timeMs, points.toList(), width)
    }
}

/** How one set is done: [pose] by how far into the rep (0 start, 1 far end). */
class SetSpec(
    val pose: (Float) -> Pose,
    val reps: Int,
    val downMs: Int,
    val upMs: Int,
    val holdMs: Int = 300,
    val restMs: Int = 700,
)

/**
 * A whole recording: a still start, [SetSpec.reps] reps, a still end. [occlude] hides these points for
 * 600 ms in the middle; one frame in twenty is dropped.
 */
fun record(cam: Camera, set: SetSpec, occlude: Set<Int> = emptySet(), hidden: Set<Int> = emptySet()): List<BodyFrame> {
    val rep = set.downMs + set.holdMs + set.upMs + set.restMs
    val lead = 1500
    val total = lead + set.reps * rep + 1500
    val occludeAt = lead + (set.reps * rep * (.2f + .6f * cam.random.nextFloat())).toInt()
    val out = ArrayList<BodyFrame>()
    var i = 0
    while (true) {
        val ms = i++ * 1000L / cam.fps
        if (ms > total) break
        if (cam.random.nextFloat() < .05f) continue
        val into = (ms - lead).toInt()
        val t = if (into < 0 || into >= set.reps * rep) 0f else {
            val x = into % rep
            when {
                x < set.downMs -> smooth(x.toFloat() / set.downMs)
                x < set.downMs + set.holdMs -> 1f
                x < set.downMs + set.holdMs + set.upMs -> 1f - smooth((x - set.downMs - set.holdMs).toFloat() / set.upMs)
                else -> 0f
            }
        }
        val gone = hidden + if (ms >= occludeAt && ms < occludeAt + 600) occlude else emptySet()
        out.add(cam.frame(set.pose(t), ms, gone))
    }
    return out
}

private fun smooth(x: Float) = x * x * (3 - 2 * x)

/** Between two poses, for a move from a start to one of the figure's drawn mistakes. */
fun between(a: Pose, b: Pose, t: Float): Pose {
    fun m(p: Vec, q: Vec) = Vec(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t)
    fun n(p: Vec?, q: Vec?) = if (p != null && q != null) m(p, q) else q ?: p
    fun f(p: Float, q: Float) = p + (q - p) * t
    return a.copy(
        hip = m(a.hip, b.hip), kn = m(a.kn, b.kn), an = m(a.an, b.an), sh = m(a.sh, b.sh),
        lean = f(a.lean, b.lean), neck = f(a.neck, b.neck), tilt = f(a.tilt, b.tilt),
        el = n(a.el, b.el), ha = n(a.ha, b.ha), foot = f(a.foot, b.foot),
        farLeg = a.farLeg?.let { l ->
            val r = b.farLeg ?: l
            l.copy(kn = m(l.kn, r.kn), an = m(l.an, r.an), hip = n(l.hip, r.hip), foot = f(l.foot, r.foot))
        },
        farArm = a.farArm?.let { l ->
            val r = b.farArm ?: l
            l.copy(el = m(l.el, r.el), ha = m(l.ha, r.ha), sh = n(l.sh, r.sh))
        },
    )
}

package com.akash.agni.figure

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws the one athlete of the app from a [Pose], as filled shapes in drawing order. The phone, the widget
 * and the watch all use this, so the athlete looks the same everywhere.
 */
object Figure {
    fun draw(pose: Pose, beard: Boolean = true): List<Shape> = Scene().also { draw(pose, it, beard = beard) }.shapes

    /** A whole frame of [motion] at [t]: its still equipment and the athlete. */
    fun frame(motion: Motion, t: Float, into: Scene = Scene()): List<Shape> =
        into.also { draw(motion.pose(t), it, motion.props) }.shapes

    /** Draws [pose] and the equipment into [scene], which is cleared first. */
    fun draw(pose: Pose, scene: Scene, still: List<Prop> = emptyList(), beard: Boolean = true) {
        scene.clear()
        for (p in still) if (!p.front) scene.add(p.shape)
        for (p in pose.props) if (!p.front) scene.add(p.shape)
        Pen(scene).athlete(pose, beard)
        for (p in still) if (p.front) scene.add(p.shape)
        for (p in pose.props) if (p.front) scene.add(p.shape)
    }
}

/** A point in a frame that is turned and moved: [u] along (ux, uy) and [w] along (vx, vy), written y down. */
private class Turned(
    val ox: Float, val oy: Float,
    val ux: Float, val uy: Float,
    val vx: Float, val vy: Float,
) {
    fun x(u: Float, w: Float) = ox + ux * u + vx * w
    fun y(u: Float, w: Float) = -(oy + uy * u + vy * w)

    fun move(p: PathData, u: Float, w: Float) = p.moveTo(x(u, w), y(u, w))
    fun line(p: PathData, u: Float, w: Float) = p.lineTo(x(u, w), y(u, w))
    fun quad(p: PathData, a: Float, b: Float, u: Float, w: Float) = p.quadTo(x(a, b), y(a, b), x(u, w), y(u, w))
    fun cubic(p: PathData, a: Float, b: Float, c: Float, d: Float, u: Float, w: Float) =
        p.cubicTo(x(a, b), y(a, b), x(c, d), y(c, d), x(u, w), y(u, w))
}

private const val RAD = DEG

private class Pen(private val scene: Scene) {
    fun athlete(p: Pose, beard: Boolean) {
        p.farArm?.let { arm(it.sh ?: (p.sh + Vec(1f, 0f)), it.el, it.ha, far = true) }
        p.farDb?.let { dumbbell(it) }
        p.farLeg?.let { leg(it.hip ?: (p.hip + Vec(1f, 0f)), it.kn, it.an, it.foot, far = true) }

        // neck, then the near leg under the torso
        val headNeck = pol(p.sh, p.neck, 4.2f)
        val head = pol(headNeck, p.tilt, 8.4f)
        cap(scene.add(Role.SKIN), pol(p.sh, p.lean, 1f), 3.3f, pol(head, 180 + p.tilt, 3f), 2.9f)
        leg(p.hip, p.kn, p.an, p.foot, far = false)
        torso(p)
        cloth(scene.add(Role.SHORT), p.hip, 6.9f, mix(p.hip, p.kn, .66f), 5.6f, .7f)
        cloth(scene.add(Role.SHORT), p.hip, 6.9f, mix(p.hip, p.sh, .2f), 6.3f, .1f)
        head(head, p.tilt, beard)
        p.db?.let { dumbbell(it) }
        val el = p.el
        val ha = p.ha
        if (el != null && ha != null) arm(p.sh2 ?: p.sh, el, ha, far = false)
    }

    private fun torso(p: Pose) {
        val back = p.lean - 90
        val belly = pol(pol(mix(p.hip, p.sh, .42f), p.lean + 90, .7f), back, p.round)
        val chest = pol(pol(mix(p.hip, p.sh, .78f), p.lean + 90, .9f), back, p.round * .9f)
        val top = pol(mix(p.hip, p.sh, .96f), back, p.round * .2f)
        val path = scene.add(Role.TEE)
        cap(path, p.hip, 6.7f, belly, 6.1f)
        cap(path, belly, 6.1f, chest, 7.1f)
        cap(path, chest, 7.1f, top, 5.2f)
    }

    private fun leg(hip: Vec, kn: Vec, an: Vec, foot: Float, far: Boolean) {
        val skin = if (far) Role.SKIN_FAR else Role.SKIN
        shank(scene.add(skin), kn, 4.1f, an, 2.45f)
        cap(scene.add(skin), mix(hip, kn, .4f), 5.3f, kn, 4.1f)
        cloth(scene.add(if (far) Role.SOCK_FAR else Role.SOCK), an, 2.6f, mix(an, kn, .2f), 2.75f, 0f)
        shoe(an, foot, far)
        cloth(scene.add(if (far) Role.SHORT_FAR else Role.SHORT), hip, 6.9f, mix(hip, kn, .66f), 5.6f, .7f)
    }

    private fun arm(sh: Vec, el: Vec, ha: Vec, far: Boolean) {
        val skin = if (far) Role.SKIN_FAR else Role.SKIN
        cap(scene.add(skin), mix(sh, el, .3f), 3.2f, el, 2.6f)
        cap(scene.add(skin), el, 2.75f, ha, 1.9f)
        circle(scene.add(skin), ha, 2.6f)
        cloth(scene.add(if (far) Role.TEE_FAR else Role.SLEEVE), sh, 4.5f, mix(sh, el, .58f), 3.7f, .5f)
    }

    private fun circle(path: PathData, c: Vec, r: Float) = path.circle(c.x, -c.y, r)

    /** A tapered capsule from a circle of radius [ra] at [a] to one of [rb] at [b]. */
    private fun cap(path: PathData, a: Vec, ra: Float, b: Vec, rb: Float) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        var d = hypot(dx, dy)
        if (d == 0f) d = 1e-6f
        if (d <= kotlin.math.abs(ra - rb)) return circle(path, if (ra > rb) a else b, max(ra, rb))
        // Angles below are on screen (y down), so a positive sweep is clockwise there.
        val an = atan2(-dy, dx)
        val g = acos((ra - rb) / d)
        val t1 = an - g
        val t2 = an + g
        path.moveTo(a.x + cos(t1) * ra, -a.y + sin(t1) * ra)
        path.lineTo(b.x + cos(t1) * rb, -b.y + sin(t1) * rb)
        path.arc(b.x, -b.y, rb, t1, 2 * g)
        path.lineTo(a.x + cos(t2) * ra, -a.y + sin(t2) * ra)
        path.arc(a.x, -a.y, ra, t2, 2 * PI.toFloat() - 2 * g)
        path.close()
    }

    /** Cloth: round at [a], a straight hem at [b], [flare] widens the hem. */
    private fun cloth(path: PathData, a: Vec, ra: Float, b: Vec, rb: Float, flare: Float) {
        val dx = b.x - a.x
        val dy = b.y - a.y
        var d = hypot(dx, dy)
        if (d == 0f) d = 1e-6f
        val ux = dx / d
        val uy = dy / d
        val fa = Turned(a.x, a.y, ux, uy, -uy, ux)
        val fb = Turned(b.x, b.y, ux, uy, -uy, ux)
        val h = rb + flare
        fa.move(path, 0f, ra)
        path.cubicTo(fa.x(d * .35f, ra), fa.y(d * .35f, ra), fb.x(-d * .3f, rb), fb.y(-d * .3f, rb), fb.x(0f, h), fb.y(0f, h))
        fb.quad(path, 1.1f, 0f, 0f, -h)
        path.cubicTo(fb.x(-d * .3f, -rb), fb.y(-d * .3f, -rb), fa.x(d * .35f, -ra), fa.y(d * .35f, -ra), fa.x(0f, -ra), fa.y(0f, -ra))
        // half circle around the back of a, from -v to +v
        path.arc(a.x, -a.y, ra, -atan2(-ux, uy), PI.toFloat())
        path.close()
    }

    /** The lower leg, with a calf. */
    private fun shank(path: PathData, k: Vec, rk: Float, a: Vec, ra: Float) {
        val dx = a.x - k.x
        val dy = a.y - k.y
        val d = hypot(dx, dy)
        val ux = dx / d
        val uy = dy / d
        val f = Turned(k.x, k.y, ux, uy, -uy, ux)
        f.move(path, 0f, -rk)
        f.cubic(path, .18f * d, -rk * 1.28f, .5f * d, -rk * 1.12f, .74f * d, -ra * 1.12f)
        f.line(path, d, -ra)
        f.line(path, d, ra)
        f.cubic(path, .7f * d, ra * 1.1f, .3f * d, rk, 0f, rk)
        path.close()
        circle(path, k, rk)
    }

    private fun shoe(an: Vec, dir: Float, far: Boolean) {
        val ux = sin(dir * RAD)
        val uy = cos(dir * RAD)
        val f = Turned(an.x, an.y, ux, uy, -uy, ux) // u toward the toes, w up
        val sole = scene.add(if (far) Role.SOLE_FAR else Role.SOLE)
        f.move(sole, -4.6f, -3f)
        f.line(sole, 10.5f, -3f)
        f.cubic(sole, 11.2f, -4.2f, 10.4f, -5f, 9.4f, -5f)
        f.line(sole, -3.8f, -5f)
        f.cubic(sole, -5f, -5f, -5.2f, -3.8f, -4.6f, -3f)
        sole.close()
        val up = scene.add(if (far) Role.SHOE_FAR else Role.SHOE)
        f.move(up, -3.6f, 1.6f)
        f.cubic(up, -4.6f, -1f, -4.6f, -2.6f, -4.2f, -3.4f)
        f.line(up, 10.2f, -3.4f)
        f.cubic(up, 10.8f, -1.6f, 8.6f, -.4f, 6f, .2f)
        f.cubic(up, 4f, .9f, 3.4f, 2.4f, 2.9f, 3.2f)
        f.line(up, -3f, 3.2f)
        up.close()
    }

    private fun head(c: Vec, tilt: Float, beard: Boolean) {
        val cr = cos(tilt * RAD)
        val sr = sin(tilt * RAD)
        val f = Turned(c.x, c.y, cr, -sr, sr, cr) // u toward the face, w up
        val face = scene.add(Role.SKIN)
        f.move(face, -4.6f, -2f)
        f.cubic(face, -5.4f, 3f, -3.5f, 6.8f, .4f, 6.8f)
        f.cubic(face, 4f, 6.8f, 5.2f, 4.2f, 5.1f, 2f)
        f.line(face, 6.3f, -.4f)
        f.cubic(face, 6.4f, -1.1f, 5.4f, -1.2f, 5.2f, -1.4f)
        f.cubic(face, 5.2f, -3.4f, 4.8f, -5.6f, 2.6f, -6f)
        f.cubic(face, .6f, -6.2f, -1f, -5.2f, -1.8f, -4f)
        face.close()
        if (beard) {
            val b = scene.add(Role.HAIR)
            f.move(b, -.6f, -2f)
            f.cubic(b, .6f, -3.4f, 3f, -2.6f, 5.2f, -2.4f)
            f.cubic(b, 5.4f, -4.4f, 4.8f, -6.4f, 2.6f, -6.7f)
            f.cubic(b, .4f, -6.8f, -1.4f, -5.4f, -1.8f, -3.6f)
            b.close()
        }
        val h = scene.add(Role.HAIR)
        f.move(h, -1.6f, -1.2f)
        f.cubic(h, -1.2f, .6f, -.4f, 1.6f, .8f, 2.6f)
        f.cubic(h, 2.6f, 3.4f, 4.2f, 3f, 5.2f, 3.2f)
        f.cubic(h, 5.6f, 6f, 3.4f, 8.3f, -.2f, 8.2f)
        f.cubic(h, -4.8f, 8.1f, -6.6f, 4.6f, -6.2f, .6f)
        f.cubic(h, -6f, -1.6f, -5.2f, -3f, -4.2f, -3.8f)
        f.cubic(h, -3.4f, -2.6f, -2.4f, -2f, -1.6f, -1.2f)
        h.close()
        scene.add(Role.EAR).circle(f.x(-1.3f, -.6f), f.y(-1.3f, -.6f), 1.25f)
    }

    private fun dumbbell(db: Dumbbell) {
        val c = db.c
        val s = db.size
        val deg = db.deg
        cap(scene.add(Role.DB_BAR), pol(c, deg, 5.4f * s), s, pol(c, deg + 180, 5.4f * s), s)
        val plates = scene.add(Role.DB_PLATES)
        plate(plates, pol(c, deg, 5f * s), deg, 5f * s, 2.1f * s, 1.1f * s)
        plate(plates, pol(c, deg, -5f * s), deg, 5f * s, 2.1f * s, 1.1f * s)
        val caps = scene.add(Role.DB_CAPS)
        plate(caps, pol(c, deg, 8f * s), deg, 3.6f * s, 1.1f * s, 1.1f * s)
        plate(caps, pol(c, deg, -8f * s), deg, 3.6f * s, 1.1f * s, 1.1f * s)
    }

    private fun plate(path: PathData, m: Vec, deg: Float, r: Float, w: Float, k: Float) {
        val ux = sin(deg * RAD)
        val uy = cos(deg * RAD)
        val f = Turned(m.x, m.y, ux, uy, uy, -ux)
        f.move(path, -w, -r + k)
        f.quad(path, -w, -r, -w + k, -r)
        f.line(path, w - k, -r)
        f.quad(path, w, -r, w, -r + k)
        f.line(path, w, r - k)
        f.quad(path, w, r, w - k, r)
        f.line(path, -w + k, r)
        f.quad(path, -w, r, -w, r - k)
        path.close()
    }
}

package com.akash.agni.figure

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * The gym equipment, as flat shapes. Coordinates are those of [Vec] (y up, floor 0); every call builds
 * ready shapes, so build still equipment once.
 */
object Props {
    private fun prop(role: Role, front: Boolean = false, build: PathData.() -> Unit) =
        Prop(Shape(role, PathData().apply(build)), front)

    private fun PathData.m(x: Float, y: Float) = moveTo(x, -y)
    private fun PathData.l(x: Float, y: Float) = lineTo(x, -y)

    /** A filled polygon through [p]. */
    fun poly(role: Role, vararg p: Vec, front: Boolean = false) = prop(role, front) {
        m(p[0].x, p[0].y)
        for (i in 1 until p.size) l(p[i].x, p[i].y)
        close()
    }

    /** A rectangle with rounded corners, [x]..[x]+[w] wide, with its bottom at [y]. */
    fun block(role: Role, x: Float, y: Float, w: Float, h: Float, r: Float = 1.5f, front: Boolean = false) =
        prop(role, front) {
            val t = y + h
            m(x + r, t)
            l(x + w - r, t)
            quadTo(x + w, -t, x + w, -(t - r))
            l(x + w, y + r)
            quadTo(x + w, -y, x + w - r, -y)
            l(x + r, y)
            quadTo(x, -y, x, -(y + r))
            l(x, t - r)
            quadTo(x, -t, x + r, -t)
            close()
        }

    /** A round-ended bar from [a] to [b], [w] thick: frames, levers, pads and cables. */
    fun bar(role: Role, a: Vec, b: Vec, w: Float, front: Boolean = false) = prop(role, front) {
        val r = w / 2
        val ang = atan2(-(b.y - a.y), b.x - a.x)
        val h = (Math.PI / 2).toFloat()
        moveTo(a.x + cos(ang - h) * r, -a.y + sin(ang - h) * r)
        lineTo(b.x + cos(ang - h) * r, -b.y + sin(ang - h) * r)
        arc(b.x, -b.y, r, ang - h, 2 * h)
        lineTo(a.x + cos(ang + h) * r, -a.y + sin(ang + h) * r)
        arc(a.x, -a.y, r, ang + h, 2 * h)
        close()
    }

    fun disc(role: Role, c: Vec, r: Float, front: Boolean = false) = prop(role, front) { circle(c.x, -c.y, r) }

    /** A flat bench whose top is at [top] from [x] to [x]+[w], standing on the floor. */
    fun bench(x: Float, top: Float, w: Float): List<Prop> = listOf(
        poly(Role.METAL, v(x + 5, top - 4), v(x + 8.4f, top - 4), v(x + 4.6f, 0), v(x + 1.2f, 0)),
        poly(Role.METAL, v(x + w - 5, top - 4), v(x + w - 8.4f, top - 4), v(x + w - 4.6f, 0), v(x + w - 1.2f, 0)),
        block(Role.PAD, x - 2, top - 4.6f, w + 4, 4.6f, 2f),
    )

    /**
     * An inclined bench: a short seat from [seatX] at height [top] going forward, and a backrest of
     * [length] that rises backward from [seatX] at [deg] above flat.
     */
    fun inclineBench(seatX: Float, top: Float, deg: Float, length: Float = 36f): List<Prop> {
        val hinge = v(seatX, top - 2.3f)
        val end = pol(hinge, 270 + deg, length)
        return listOf(
            bar(Role.METAL, v(seatX + 9, top - 4), v(seatX + 11, 0), 3f),
            bar(Role.METAL, mix(hinge, end, .7f), v(mix(hinge, end, .7f).x, 0), 3f),
            bar(Role.METAL, v(mix(hinge, end, .7f).x - 6, 1.5f), v(seatX + 15, 1.5f), 3f),
            bar(Role.PAD, v(seatX + 1, top - 2.3f), v(seatX + 15, top - 2.3f), 4.6f),
            bar(Role.PAD, hinge, end, 4.6f),
        )
    }

    fun box(x: Float, w: Float, h: Float): List<Prop> = listOf(block(Role.BOX, x, 0f, w, h, 1.5f))

    /** An exercise mat on the floor. */
    fun mat(x: Float, w: Float): List<Prop> = listOf(block(Role.MAT, x, -1.2f, w, 2.2f, 1.1f))

    /** A cable station: a post at [x] with its weight stack and the pulley wheel at height [pulleyY] toward +[dir]. */
    fun cableStack(x: Float, pulleyY: Float, height: Float = 92f, dir: Float = 1f): List<Prop> = listOf(
        block(Role.METAL, x - 2.5f, 0f, 5f, height, 2f),
        block(Role.PAD, x - 7f, 8f, 14f, 24f, 1.5f),
        block(Role.METAL, x - 7f, 17f, 14f, 1f, .4f),
        block(Role.METAL, x - 7f, 25f, 14f, 1f, .4f),
        block(Role.METAL, x - 9f, 0f, 18f, 3f, 1.5f),
        bar(Role.METAL, v(x, pulleyY), v(x + dir * 6, pulleyY), 3f),
        disc(Role.PAD, v(x + dir * 6, pulleyY), 3.4f),
        disc(Role.METAL, v(x + dir * 6, pulleyY), 1.2f),
    )

    /** A thin cable or strap. */
    fun cable(a: Vec, b: Vec, front: Boolean = false) = bar(Role.CABLE, a, b, 1f, front)

    /** A resistance band, stretched from [a] to [b]. */
    fun band(a: Vec, b: Vec, front: Boolean = false) = bar(Role.BAND, a, b, 1.8f, front)

    /** A suspension strap from its [anchor] to the handle. */
    fun strap(anchor: Vec, handle: Vec, front: Boolean = false): List<Prop> = listOf(
        bar(Role.BAND, anchor, handle, 1.5f, front),
        disc(Role.PAD, anchor, 2f, front),
        disc(Role.PAD, handle, 1.8f, front),
    )
}

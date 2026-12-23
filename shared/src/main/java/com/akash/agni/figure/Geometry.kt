package com.akash.agni.figure

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A point of the figure. Standing height is 100, the floor is y = 0, **y goes up** and the athlete faces +x.
 * Only the drawn [PathData] flips y for the screen, so poses read like a side view on paper.
 */
data class Vec(val x: Float, val y: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y)
    operator fun times(k: Float) = Vec(x * k, y * k)
    fun dist(o: Vec): Float = hypot(o.x - x, o.y - y)
}

fun v(x: Number, y: Number) = Vec(x.toFloat(), y.toFloat())

fun hypot(x: Float, y: Float): Float = sqrt(x * x + y * y)

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

fun mix(a: Vec, b: Vec, t: Float) = Vec(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

internal const val DEG = (Math.PI / 180.0).toFloat()

/** The point [r] away from [o] in direction [deg]: 0 is up, 90 is forward, 180 is down. */
fun pol(o: Vec, deg: Float, r: Float) = Vec(o.x + sin(deg * DEG) * r, o.y + cos(deg * DEG) * r)

/** Bone lengths. Every pose keeps them, so the athlete never stretches while moving. */
object Bones {
    const val SHIN = 23.5f
    const val THIGH = 24.5f
    const val TORSO = 29f
    const val UPPER_ARM = 16f
    const val FOREARM = 14.5f
    /** Ankle height of a foot that stands flat on the floor. */
    const val ANKLE = 5f
}

/**
 * The middle joint of two segments from [a] to [b] (a knee between hip and ankle, an elbow between
 * shoulder and hand). [side] +1 puts it clockwise of the line a→b, -1 the other way. A target that is out
 * of reach is pulled in to 99.9% of the full length, so keep [b] within reach where it must not move.
 */
fun ik(a: Vec, b: Vec, l1: Float, l2: Float, side: Int): Vec {
    var dx = b.x - a.x
    var dy = b.y - a.y
    var d = hypot(dx, dy)
    val reach = (l1 + l2) * .999f
    if (d > reach) {
        dx *= reach / d
        dy *= reach / d
        d = reach
    }
    val k = (l1 * l1 - l2 * l2 + d * d) / (2 * d)
    val h = sqrt(max(0f, l1 * l1 - k * k))
    return Vec(a.x + dx * k / d + side * dy * h / d, a.y + dy * k / d - side * dx * h / d)
}

package com.akash.agni.figure

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Helpers to build poses that keep the bone lengths. */

/** The direction from [a] to [b] in degrees, 0 = up and 90 = forward. */
internal fun angle(a: Vec, b: Vec): Float = atan2(b.x - a.x, b.y - a.y) / DEG

/** The shoulder of a straight back that leans [lean] from [hip]. */
internal fun shoulder(hip: Vec, lean: Float) = pol(hip, lean, Bones.TORSO)

internal fun knee(hip: Vec, an: Vec, side: Int = -1) = ik(hip, an, Bones.THIGH, Bones.SHIN, side)

internal fun elbow(sh: Vec, ha: Vec, side: Int = 1) = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, side)

/** Sole corners of the shoe, as (toward the toes, up) from the ankle. */
private val SOLE = floatArrayOf(-4.6f, -3f, -3.8f, -5f, 9.4f, -5f, 10.9f, -4.3f, 10.5f, -3f)

private fun soleOffset(foot: Float, u: Float, w: Float): Vec {
    val ux = sin(foot * DEG)
    val uy = cos(foot * DEG)
    return Vec(ux * u - uy * w, uy * u + ux * w)
}

/** The ankle height at which a foot turned to [foot] touches the floor with its lowest point. */
internal fun ankleHeight(foot: Float): Float {
    var low = 0f
    for (i in SOLE.indices step 2) low = minOf(low, soleOffset(foot, SOLE[i], SOLE[i + 1]).y)
    return -low
}

/** The ankle of a foot whose toe stays on [toe] while the heel lifts (the foot turns to [foot]). */
internal fun ankleOverToe(toe: Vec, foot: Float): Vec = toe - soleOffset(foot, 9.4f, -5f)

/** The leg on the far side: the near leg seen a little from the side, moved by [o]. */
internal fun farLeg(hip: Vec, an: Vec, foot: Float = 90f, o: Vec = Vec(3.2f, 1.1f), side: Int = -1): FarLeg {
    val h = hip + Vec(1.4f, .4f)
    val a = an + o
    // Translate the whole leg when the far ankle would be out of reach, so that no bone stretches.
    if (h.dist(a) > (Bones.THIGH + Bones.SHIN) * .998f) {
        return FarLeg(knee(hip, an, side) + o, a, foot, hip + o)
    }
    return FarLeg(knee(h, a, side), a, foot, h)
}

/** The arm on the far side: the near arm moved by [o]. */
internal fun farArm(sh: Vec, el: Vec, ha: Vec, o: Vec = Vec(2.8f, .7f)) = FarArm(el + o, ha + o, sh + o)

/** Smooth start and stop for a part of a move: 0 before [from], 1 after [to]. */
internal fun ease(t: Float, from: Float = 0f, to: Float = 1f): Float {
    val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

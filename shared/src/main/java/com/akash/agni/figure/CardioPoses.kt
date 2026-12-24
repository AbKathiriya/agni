package com.akash.agni.figure

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Cardio machines, walking, the free activity and the rest day. Most of these go round ([Motion.loops]). */
internal object CardioPoses {
    private const val TAU = (2 * PI).toFloat()

    fun motion(id: String): Motion? = when (id) {
        "bike_warmup" -> bikeMotion(30f, "Easy pace", "Easy pace")
        "bike_intervals" -> bikeMotion(46f, "Easy", "Hard")
        "elliptical_intervals" -> Motion(
            { elliptical(it) }, "Push with your legs", "Push with your legs",
            props = ellipticalFrame(), viewBox = ViewBox(-55f, -122f, 110f, 128f), loops = true,
        )
        "stair_climber" -> Motion(
            { stairs(it, 7f) }, "Stand upright", "Whole foot on the step",
            props = stairFrame(), viewBox = ViewBox(-55f, -122f, 110f, 128f), loops = true,
            mistakes = listOf(Mistake("Leaning on the rails", stairs(0f, 38f))),
        )
        "treadmill_warmup" -> treadmill(1.5f, 4f)
        "incline_walk" -> treadmill(8f, 10f)
        "long_walk" -> Motion(
            { gait(it, 6f, 0f, v(0, 0)) }, "Brisk pace", "Swing your arms", loops = true,
        )
        "free_activity" -> Motion(
            { badminton(it) }, "Racket back", "Reach up high",
            viewBox = ViewBox(-58f, -140f, 116f, 146f),
        )
        "rest" -> Motion({ rest() }, "Rest", "Rest")
        else -> null
    }

    private fun frac(x: Float) = x - kotlin.math.floor(x)

    // ---------- walking ----------

    /** Half of the distance a foot covers while it is on the ground. */
    private const val STRIDE = 13.5f

    /** The ankle and foot direction of one leg at [p] (0 = heel strike) of a walking cycle. */
    private fun gaitFoot(p: Float): Pair<Vec, Float> {
        if (p < .6f) {
            val s = p / .6f
            val foot = if (s < .2f) lerp(76f, 90f, s / .2f) else lerp(90f, 122f, ease(s, .65f, 1f))
            return Vec(lerp(STRIDE, -STRIDE, s), ankleHeight(foot)) to foot
        }
        val q = (p - .6f) / .4f
        val foot = lerp(122f, 76f, q)
        val from = Vec(-STRIDE, ankleHeight(122f))
        val to = Vec(STRIDE, ankleHeight(76f))
        return mix(from, to, ease(q)) + Vec(0f, 5f * sin(PI.toFloat() * q)) to foot
    }

    /** A walk cycle on ground that rises [slope] degrees, with its middle at [origin]. */
    private fun gait(t: Float, lean: Float, slope: Float, origin: Vec): Pose {
        val c = cos(slope * DEG)
        val s = sin(slope * DEG)
        fun up(p: Vec) = Vec(origin.x + p.x * c - p.y * s, origin.y + p.x * s + p.y * c)
        val hip = up(Vec(0f, 49.3f + .7f * cos(2 * TAU * t)))
        val (nearAn, nearFoot) = gaitFoot(frac(t))
        val (farAn, farFoot) = gaitFoot(frac(t + .5f))
        val an = up(nearAn)
        val far = up(farAn)
        val farHip = hip + Vec(.6f, 0f)
        val sh = shoulder(hip, lean)
        // Arms swing against the legs.
        fun arm(at: Vec, swing: Float): Pair<Vec, Vec> {
            val dir = 180f - swing * 24f
            val el = pol(at, dir, Bones.UPPER_ARM)
            return el to pol(el, dir - 50f + swing * 8f, Bones.FOREARM)
        }
        val swing = -cos(TAU * t)
        val (el, ha) = arm(sh, swing)
        val farSh = sh + Vec(1f, 0f)
        val (farEl, farHa) = arm(farSh, -swing)
        return Pose(
            hip, knee(hip, an), an, sh, lean, lean * .6f, 2f, el, ha, nearFoot - slope,
            farLeg = FarLeg(knee(farHip, far), far, farFoot - slope, farHip),
            farArm = FarArm(farEl, farHa, farSh),
        )
    }

    private fun treadmill(slope: Float, lean: Float): Motion {
        val origin = v(-3, 12)
        val rise = tan(slope * DEG)
        fun deck(x: Float, below: Float) = v(x, origin.y + (x - origin.x) * rise - below)
        val props = listOf(
            Props.bar(Role.METAL, deck(30f, 4f), v(31, 2), 4f),
            Props.bar(Role.METAL, deck(-32f, 4f), v(-33, 2), 4f),
            Props.poly(Role.BOX, deck(-36f, 0f), deck(34f, 0f), deck(34f, 6f), deck(-36f, 6f)),
            Props.disc(Role.PAD, deck(-35f, 3f), 3f),
            Props.disc(Role.PAD, deck(33f, 3f), 3f),
            Props.bar(Role.METAL, deck(31f, 2f), v(36, 72), 3.5f),
            Props.bar(Role.METAL, v(35, 62), v(22, 62), 2.6f),
            Props.block(Role.PAD, 31f, 70f, 10f, 8f, 2f),
        )
        return Motion(
            { gait(it, lean, slope, origin) }, "Walk tall", "Hands free", props = props,
            viewBox = ViewBox(-55f, -124f, 110f, 130f), loops = true,
        )
    }

    // ---------- bike ----------

    private val CRANK = v(2, 19)
    private val SADDLE_HIP = v(-12, 58.5)

    private fun bikeMotion(lean: Float, start: String, end: String) = Motion(
        { bike(it, lean) }, start, end, props = bikeFrame(), loops = true,
    )

    private fun bikeFrame(): List<Prop> = listOf(
        Props.disc(Role.BOX, v(24, 17), 14f),
        Props.disc(Role.METAL, v(24, 17), 4f),
        Props.block(Role.METAL, -26f, 0f, 62f, 3.5f),
        Props.bar(Role.METAL, v(-18, 2), v(-10, 10), 3.5f),
        Props.bar(Role.METAL, CRANK, v(-13, 49), 4f),
        Props.bar(Role.METAL, CRANK, v(-10, 10), 3.5f),
        Props.bar(Role.METAL, CRANK, v(24, 17), 3.5f),
        Props.bar(Role.METAL, v(22, 20), v(21, 65), 3.5f),
        Props.bar(Role.PAD, v(17, 66), v(27, 66), 3f),
        Props.bar(Role.PAD, v(-18, 50.6), v(-7, 50.6), 4f),
    )

    private fun bike(t: Float, lean: Float): Pose {
        val a = TAU * t
        fun pedal(phase: Float) = CRANK + Vec(7f * sin(a + phase), 7f * cos(a + phase))
        val hip = SADDLE_HIP
        val near = pedal(0f)
        val far = pedal(PI.toFloat())
        val an = near + v(-4, 6)
        val farAn = far + v(-4, 6)
        val farHip = hip + v(1, .4)
        val sh = shoulder(hip, lean)
        val ha = v(21, 68)
        val el = elbow(sh, ha)
        return Pose(
            hip, knee(hip, an), an, sh, lean, lean * .6f, 4f, el, ha, 96f,
            farLeg = FarLeg(knee(farHip, farAn), farAn, 96f, farHip),
            farArm = farArm(sh, el, ha, v(1.2, .6)),
            props = listOf(
                Props.bar(Role.METAL, CRANK, far, 2.2f),
                Props.bar(Role.PAD, far + v(-3, 0), far + v(4, 0), 2f),
                Props.bar(Role.METAL, CRANK, near, 2.2f),
                Props.disc(Role.PAD, CRANK, 3f),
                Props.bar(Role.PAD, near + v(-3, 0), near + v(4, 0), 2f),
            ),
        )
    }

    // ---------- elliptical ----------

    private val MOVING_PIVOT = v(27, 12)

    private fun ellipticalFrame(): List<Prop> = listOf(
        Props.block(Role.METAL, -34f, 0f, 70f, 3.5f),
        Props.disc(Role.BOX, v(-27, 17), 13f),
        Props.disc(Role.METAL, v(-27, 17), 4f),
        Props.bar(Role.METAL, v(30, 3), v(31, 84), 4f),
        Props.block(Role.PAD, 27f, 83f, 10f, 9f, 2f),
    )

    private fun elliptical(t: Float): Pose {
        val a = TAU * t
        fun ankle(phase: Float) = Vec(-1f + 13f * cos(a + phase), 17.5f + 4f * sin(a + phase))
        val hip = v(-2, 60)
        val an = ankle(0f)
        val farAn = ankle(PI.toFloat())
        val farHip = hip + v(.8, .3)
        val sh = shoulder(hip, 6f)
        // Each hand moves against the foot on its side.
        val ha = v(19 - 6 * cos(a), 73)
        val farHa = v(19 + 6 * cos(a), 73)
        val farSh = sh + v(1, 0)
        fun footPlate(at: Vec) = listOf(
            Props.bar(Role.METAL, v(-24, 16), at + v(-5, -6.6f), 2.4f),
            Props.bar(Role.PAD, at + v(-6, -6.4f), at + v(11, -6.4f), 2.8f),
        )
        fun handle(hand: Vec) = Props.bar(Role.METAL, MOVING_PIVOT, hand + v(.6, 5), 2.6f)
        return Pose(
            hip, knee(hip, an), an, sh, 6f, 4f, 0f, elbow(sh, ha), ha, 92f,
            farLeg = FarLeg(knee(farHip, farAn), farAn, 92f, farHip),
            farArm = FarArm(elbow(farSh, farHa), farHa, farSh),
            props = listOf(handle(farHa)) + footPlate(farAn) + footPlate(an) + handle(ha),
        )
    }

    // ---------- stair climber ----------

    private const val RUN = 15f
    private const val RISE = 10f

    private fun stairFrame(): List<Prop> = listOf(
        Props.block(Role.METAL, -28f, 0f, 64f, 4f),
        Props.bar(Role.METAL, v(33, 3), v(33, 92), 4f),
        Props.block(Role.PAD, 29f, 90f, 10f, 9f, 2f),
    )

    /** [t] is two steps: each foot rides one step down while the other steps up. */
    private fun stairs(t: Float, lean: Float): Pose {
        val high = v(11, 28)
        val low = high - Vec(RUN, RISE)
        fun foot(p: Float): Vec {
            if (p < .5f) return mix(high, low, p * 2)
            val q = (p - .5f) * 2
            val lift = sin(PI.toFloat() * q)
            return mix(low, high, ease(q)) + Vec(-3f * lift, 7f * lift)
        }
        val hip = v(if (lean > 20) -8.0 else 0.0, 63.0)
        val an = foot(frac(t))
        val farAn = foot(frac(t + .5f))
        val farHip = hip + v(.8, .3)
        val sh = shoulder(hip, lean)
        val ha = v(23, 79)
        val el = elbow(sh, ha)
        val s = frac(2 * t)
        // The flight moves down and back with the foot that stands on it.
        val steps = (-2..2).flatMap { k ->
            val x = high.x - 6f - RUN * s + RUN * k
            val top = high.y - Bones.ANKLE - RISE * s + RISE * k
            val from = maxOf(x, -24f)
            val width = minOf(x + RUN, 30f) - from
            if (width < 4f || top < 6f) {
                emptyList()
            } else {
                listOf(
                    Props.block(Role.BOX, from, 4f, width + .4f, top - 4f, .4f),
                    Props.block(Role.METAL, from, top - 1.6f, width + .4f, 1.6f, .6f),
                )
            }
        }
        return Pose(
            hip, knee(hip, an), an, sh, lean, lean * .6f, if (lean > 20) 30f else 0f, el, ha, 90f,
            farLeg = FarLeg(knee(farHip, farAn), farAn, 90f, farHip),
            farArm = farArm(sh, el, ha, v(1.4, .5)),
            props = steps + Props.bar(Role.METAL, v(33, 74), v(19, 79), 2.6f) + Props.disc(Role.PAD, ha, 2f, front = true),
        )
    }

    // ---------- free activity: a badminton clear ----------

    private fun racket(ha: Vec, dir: Float): List<Prop> {
        val throat = pol(ha, dir, 12f)
        val c = pol(throat, dir, 8f)
        val ring = (0 until 12).map { i ->
            fun at(k: Int): Vec {
                val a = TAU * k / 12
                return pol(pol(c, dir, 8f * cos(a)), dir + 90, 6f * sin(a))
            }
            Props.bar(Role.PAD, at(i), at(i + 1), 1.5f, front = true)
        }
        return ring + Props.bar(Role.PAD, ha, throat, 1.8f, front = true)
    }

    private fun badminton(t: Float): Pose {
        val e = ease(t)
        val an = v(12, Bones.ANKLE)
        val backFoot = lerp(96f, 122f, e)
        val back = ankleOverToe(v(-8, 0), backFoot)
        val hip = mix(v(-2.5, 48.5), v(1.5, 51), e)
        val lean = lerp(-7f, 4f, e)
        val sh = shoulder(hip, lean)
        // Racket arm: elbow high and back, then straight up and a little in front.
        val upper = lerp(255f, 401f, e)
        val fore = lerp(345f, 382f, e)
        val el = pol(sh, upper, Bones.UPPER_ARM)
        val ha = pol(el, fore, Bones.FOREARM)
        val farSh = sh + v(1, 0)
        val farEl = pol(farSh, lerp(48f, 150f, e), Bones.UPPER_ARM)
        val farHa = pol(farEl, lerp(30f, 100f, e), Bones.FOREARM)
        val farHip = hip + v(1, .3)
        val shuttle = v(31, 127)
        return Pose(
            hip, knee(hip, an), an, sh, lean, lean * .4f, -14f, el, ha,
            farLeg = FarLeg(knee(farHip, back), back, backFoot, farHip),
            farArm = FarArm(farEl, farHa, farSh),
            props = racket(ha, lerp(325f, 385f, e)) + listOf(
                Props.poly(Role.METAL, shuttle + v(0, 0), shuttle + v(7, 1.5), shuttle + v(5, 6)),
                Props.disc(Role.PAD, shuttle, 1.8f),
            ),
        )
    }

    // ---------- rest day ----------

    private fun rest(): Pose {
        val hip = v(-6, 7.4)
        val lean = -24f
        val sh = shoulder(hip, lean)
        val an = v(20, Bones.ANKLE)
        val farAn = v(40, 6.2)
        val ha = v(-24, 4.6)
        val farHa = v(9, 30.5)
        return Pose(
            hip, knee(hip, an), an, sh, lean, -14f, -6f, elbow(sh, ha, -1), ha,
            farLeg = FarLeg(knee(hip + v(1, 0), farAn), farAn, 18f, hip + v(1, 0)),
            farArm = FarArm(elbow(sh + v(1, 0), farHa), farHa, sh + v(1, 0)),
        )
    }
}

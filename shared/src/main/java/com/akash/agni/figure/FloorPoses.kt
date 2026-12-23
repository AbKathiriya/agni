package com.akash.agni.figure

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Mat work: the bridge and the core moves. */
internal object FloorPoses {
    private val LOW = ViewBox(-60f, -66f, 120f, 72f)

    fun motion(id: String): Motion? = when (id) {
        "glute_bridge" -> Motion(
            { bridge(it) }, "Feet close, ribs down", "Squeeze and lift",
            props = Props.mat(-48f, 88f), viewBox = LOW,
            mistakes = listOf(Mistake("Lower back arches", bridge(1f, lift = 40f, arch = -4.5f))),
        )
        "dead_bug" -> Motion(
            { deadBug(it) }, "Knees over hips", "Opposite arm and leg long",
            props = Props.mat(-44f, 78f), viewBox = ViewBox(-66f, -68f, 132f, 74f),
            mistakes = listOf(Mistake("Lower back lifts", deadBug(1f, arch = -5f))),
        )
        "plank" -> Motion(
            { plank(it) }, "Knees down", "One straight line",
            props = Props.mat(-52f, 100f), viewBox = LOW,
            mistakes = listOf(Mistake("Hips sag", plankFault(8.6f).copy(round = -3.5f)), Mistake("Hips too high", plankFault(32f))),
        )
        "side_plank" -> Motion(
            { sidePlank(it) }, "Elbow under shoulder", "Hips up, straight line",
            props = Props.mat(-52f, 92f), viewBox = ViewBox(-60f, -78f, 120f, 84f),
            mistakes = listOf(Mistake("Hips drop", sidePlank(0f).copy(round = -4f))),
        )
        "bird_dog" -> Motion(
            { birdDog(it) }, "Hands and knees", "Reach long and level",
            props = Props.mat(-40f, 70f), viewBox = ViewBox(-68f, -72f, 128f, 78f),
            mistakes = listOf(Mistake("Leg too high, neck craned", birdDog(1f, legDir = 298f, neckCrane = true))),
        )
        else -> null
    }

    // ---------- glute bridge (on the back, head to the left) ----------

    private val BRIDGE_SH = v(-22, 8)

    private fun bridge(t: Float, lift: Float = 25f, arch: Float = 0f): Pose {
        val a = lerp(0f, lift, t) * DEG
        val sh = BRIDGE_SH
        val hip = sh + Vec(cos(a) * Bones.TORSO, sin(a) * Bones.TORSO)
        val an = v(27, Bones.ANKLE + 1)
        val ha = v(sh.x + 29.6f, 3.8f)
        val el = elbow(sh, ha, -1)
        return Pose(
            hip, knee(hip, an), an, sh, angle(hip, sh), 270f, -90f, el, ha,
            farLeg = farLeg(hip, an, o = v(2.6, 1.6)),
            farArm = farArm(sh, el, ha, v(1.5, 1.4)),
            round = arch,
        )
    }

    // ---------- dead bug ----------

    private fun deadBug(t: Float, arch: Float = 0f): Pose {
        val sh = v(-22, 8)
        val hip = sh + v(Bones.TORSO, 0)
        // Near leg stays in tabletop; the far leg reaches out, opposite to the near arm that goes overhead.
        val kn = pol(hip, 0f, Bones.THIGH)
        val an = pol(kn, 90f, Bones.SHIN)
        val farHip = hip + v(1.4, .4)
        val farKn = pol(farHip, lerp(0f, 74f, t), Bones.THIGH)
        val farAn = pol(farKn, lerp(90f, 84f, t), Bones.SHIN)
        val arm = lerp(0f, -78f, t)
        val el = pol(sh, arm, Bones.UPPER_ARM)
        val ha = pol(el, arm, Bones.FOREARM)
        val stayEl = pol(sh + v(2.6, 0), 3f, Bones.UPPER_ARM)
        return Pose(
            hip, kn, an, sh, 270f, 270f, -90f, el, ha, foot = 8f,
            farLeg = FarLeg(farKn, farAn, lerp(8f, 2f, t), farHip),
            farArm = FarArm(stayEl, pol(stayEl, 3f, Bones.FOREARM), sh + v(2.6, 0)),
            round = arch,
        )
    }

    // ---------- forearm plank (head to the right) ----------

    private val PLANK_AN = v(-48, ankleHeight(166f))
    private val PLANK_EL = v(27.25f, 3.4f)

    private fun plankPose(sh: Vec, hip: Vec, kn: Vec, an: Vec): Pose {
        val el = PLANK_EL
        val ha = el + v(Bones.FOREARM, 0)
        val lean = angle(hip, sh)
        return Pose(
            hip, kn, an, sh, lean, lean + 4, lean + 8, el, ha, foot = 166f,
            farLeg = FarLeg(kn + v(1.5, 1.6), an + v(1.5, 1.6), 166f, hip + v(1.5, 1.6)),
            farArm = farArm(sh, el, ha, v(2, 1.4)),
        )
    }

    /** t 0: resting on the knees; t 1: the full plank, shoulders, hips and ankles in one line. */
    private fun plank(t: Float): Pose {
        val shY = PLANK_EL.y + Bones.UPPER_ARM - .05f
        val straight = Bones.TORSO + Bones.THIGH + Bones.SHIN
        val rise = (shY - PLANK_AN.y) / straight
        val straightKneeY = PLANK_AN.y + rise * Bones.SHIN
        val kneeY = lerp(4.6f, straightKneeY, t)
        val dy = kneeY - PLANK_AN.y
        val kn = Vec(PLANK_AN.x + sqrt(Bones.SHIN * Bones.SHIN - dy * dy), kneeY)
        val long = Bones.THIGH + Bones.TORSO
        val sh = Vec(kn.x + sqrt(long * long - (shY - kneeY) * (shY - kneeY)), shY)
        return plankPose(sh, mix(kn, sh, Bones.THIGH / long), kn, PLANK_AN)
    }

    private fun plankFault(hipY: Float): Pose {
        val sh = v(PLANK_EL.x, PLANK_EL.y + Bones.UPPER_ARM - .05f)
        val dy = sh.y - hipY
        val hip = Vec(sh.x - sqrt(Bones.TORSO * Bones.TORSO - dy * dy), hipY)
        // The toes may slide a little so that the legs stay straight.
        val down = hip.y - PLANK_AN.y
        val an = Vec(hip.x - sqrt(47.8f * 47.8f - down * down), PLANK_AN.y)
        return plankPose(sh, hip, knee(hip, an), an)
    }

    // ---------- side plank (seen from the front, propped on the lower forearm) ----------

    private fun sidePlank(t: Float): Pose {
        val an = v(-44, ankleHeight(162f))
        val el = v(30, 3.4)
        val low = v(12, 8.5)
        // At the top the body is one line; on the way down the hips drop toward the mat.
        val topSh = el + v(0, Bones.UPPER_ARM)
        val hipLow = 8.5f
        val hipHigh = an.y + (topSh.y - an.y) * (Bones.THIGH + Bones.SHIN) / (Bones.THIGH + Bones.SHIN + Bones.TORSO)
        val hipY = lerp(hipLow, hipHigh, t)
        // The upper arm swings a few degrees around the elbow, so that the straight legs keep reaching the feet.
        val legs = (Bones.THIGH + Bones.SHIN) * .999f
        var tilt = 0f
        var sh = topSh
        var hip = low
        repeat(6) {
            sh = pol(el, tilt, Bones.UPPER_ARM)
            hip = Vec(an.x + sqrt(legs * legs - (hipY - an.y) * (hipY - an.y)), hipY)
            val dx = sqrt(Bones.TORSO * Bones.TORSO - (sh.y - hipY) * (sh.y - hipY))
            tilt = kotlin.math.asin(((hip.x + dx - el.x) / Bones.UPPER_ARM).coerceIn(-.5f, .5f)) / DEG
        }
        sh = pol(el, tilt, Bones.UPPER_ARM)
        val lean = angle(hip, sh)
        val kn = knee(hip, an)
        // Top arm points at the ceiling; the lower one props the body.
        val topEl = pol(sh, 0f, Bones.UPPER_ARM)
        return Pose(
            hip, kn, an, sh, lean, lean, lean + 6, topEl, pol(topEl, 0f, Bones.FOREARM), foot = 162f,
            farLeg = FarLeg(kn + v(1, 2.2), an + v(1, 2.2), 162f, hip + v(1, 2.2)),
            farArm = FarArm(el, el + v(Bones.FOREARM, 0), sh),
        )
    }

    // ---------- bird dog (on hands and knees, facing right) ----------

    private fun birdDog(t: Float, legDir: Float = 270f, neckCrane: Boolean = false): Pose {
        val hip = v(-10, 29.2)
        val sh = hip + v(28.75, 3.75)
        val lean = angle(hip, sh)
        val kn = v(hip.x, hip.y - Bones.THIGH)
        val an = pol(kn, 269f, Bones.SHIN)
        // The near arm reaches forward, the opposite (far) leg back.
        val dir = lerp(180f, 82f, t)
        val el = pol(sh, dir, Bones.UPPER_ARM)
        val ha = pol(el, dir, Bones.FOREARM)
        val farHip = hip + v(1.6, 1)
        val farKn = pol(farHip, lerp(180f, legDir, t), Bones.THIGH)
        val farAn = pol(farKn, lerp(269f, legDir, t), Bones.SHIN)
        val stay = sh + v(3, 1)
        val stayEl = pol(stay, 180f, Bones.UPPER_ARM)
        val neck = if (neckCrane) 50f else 92f
        val tilt = if (neckCrane) 15f else 76f
        return Pose(
            hip, kn, an, sh, lean, neck, tilt, el, ha, foot = 262f,
            farLeg = FarLeg(farKn, farAn, lerp(262f, 252f, t), farHip),
            farArm = FarArm(stayEl, pol(stayEl, 180f, Bones.FOREARM), stay),
        )
    }
}

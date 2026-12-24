package com.akash.agni.figure

/** Squats, hinges, lunges and leg machines. */
internal object LegPoses {
    fun motion(id: String): Motion? = when (id) {
        "goblet_squat" -> Motion(
            { goblet(it) }, "Stand tall", "Sit between your heels",
            mistakes = listOf(Mistake("Chest drops forward", gobletChestDrop()), Mistake("Heels lift", gobletHeelsUp())),
        )
        "db_rdl" -> Motion(
            { rdl(it) }, "Stand tall", "Hips back, flat back",
            mistakes = listOf(Mistake("Back rounds", rdlRound()), Mistake("Knees bend too much", rdlSquat())),
        )
        "split_squat" -> Motion(
            { splitSquat(it) }, "Long step", "Back knee straight down",
            mistakes = listOf(Mistake("Chest tips forward", splitSquat(1f, lean = 40f))),
        )
        "trx_split_squat" -> Motion(
            { trxSplit(it) }, "Hold the strap", "Back knee straight down",
            props = listOf(Props.block(Role.METAL, 40f, 0f, 4f, 112f), Props.bar(Role.METAL, v(32, 112), v(44, 112), 3f)),
            viewBox = ViewBox(-55f, -118f, 110f, 124f),
        )
        "cable_pull_through" -> Motion(
            { pullThrough(it) }, "Stand, squeeze glutes", "Hips back",
            props = Props.cableStack(PULLEY.x - 6f, PULLEY.y, 62f),
            mistakes = listOf(Mistake("Squatting down", pullSquat())),
        )
        "leg_curl" -> Motion(
            { legCurl(it) }, "Legs long", "Heels down and back",
            props = curlSeat(),
            mistakes = listOf(Mistake("Hips lift off the seat", legCurl(1f, lift = 7f))),
        )
        "leg_press" -> Motion(
            { legPress(it) }, "Soft knees", "Knees near 90°",
            props = pressSeat(),
            mistakes = listOf(Mistake("Knees locked", legPress(0f, reach = 47.9f))),
        )
        "walking_lunge" -> Motion(
            { walkingLunge(it) }, "Feet together", "Long step, back knee down",
        )
        "step_up" -> Motion(
            { stepUp(it) }, "Whole foot on the box", "Stand on the box",
            props = Props.box(0f, 28f, BOX),
            viewBox = ViewBox(-55f, -128f, 110f, 134f),
        )
        else -> null
    }

    // ---------- goblet squat ----------

    /** A dumbbell held upright against the chest, elbows down. */
    private fun gobletArms(hip: Vec, kn: Vec, an: Vec, sh: Vec, lean: Float, tilt: Float, foot: Float = 90f, neck: Float = lean * .6f): Pose {
        val c = pol(sh, lean + 168, 7.5f) + pol(v(0, 0), lean + 90, 12.4f)
        val ha = c + v(-1.5, 2.2)
        val el = elbow(sh, ha)
        return Pose(
            hip, kn, an, sh, lean, neck, tilt, el, ha, foot,
            farLeg = farLeg(hip, an, foot, v(3.4, 1.2)),
            db = Dumbbell(c + v(.2, -2.6), lean * .4f, 1.05f),
        )
    }

    private fun goblet(t: Float): Pose {
        val an = v(0, Bones.ANKLE)
        // The hips go back first, so the knees stay over the toes on the way down.
        val back = kotlin.math.sin(t * Math.PI.toFloat() / 2)
        val hip = v(lerp(-.5f, -15.5f, back), lerp(52.6f, 29.2f, t))
        val lean = lerp(3f, 29f, t)
        return gobletArms(hip, knee(hip, an), an, shoulder(hip, lean), lean, lerp(0f, 9f, t))
    }

    private fun gobletChestDrop(): Pose {
        val an = v(0, Bones.ANKLE)
        val hip = v(-15, 34)
        return gobletArms(hip, knee(hip, an), an, shoulder(hip, 52f), 52f, 30f)
    }

    private fun gobletHeelsUp(): Pose {
        val an = ankleOverToe(v(9.4, 0), 112f)
        val hip = v(-9, 30)
        return gobletArms(hip, knee(hip, an), an, shoulder(hip, 30f), 30f, 10f, foot = 112f)
    }

    // ---------- Romanian deadlift ----------

    private fun hinge(hip: Vec, lean: Float, ha: Vec, tilt: Float, neck: Float = lean * .92f, sh: Vec = shoulder(hip, lean), round: Float = 0f): Pose {
        val an = v(0, Bones.ANKLE)
        val el = elbow(sh, ha)
        return Pose(
            hip, knee(hip, an), an, sh, lean, neck, tilt, el, ha,
            farLeg = farLeg(hip, an),
            farArm = farArm(sh, el, ha),
            db = Dumbbell(ha, 90f, .95f),
            farDb = Dumbbell(ha + v(2.8, .7), 90f, .95f),
            round = round,
        )
    }

    /** The hand hangs straight down from the shoulder, at [x], with a nearly straight arm. */
    private fun hanging(sh: Vec, x: Float): Vec {
        val dx = x - sh.x
        val reach = (Bones.UPPER_ARM + Bones.FOREARM) * .995f
        return Vec(x, sh.y - kotlin.math.sqrt(maxOf(0f, reach * reach - dx * dx)))
    }

    private fun rdl(t: Float): Pose {
        val hip = mix(v(-.5, 52.4), v(-14, 47.6), t)
        val lean = lerp(3f, 73f, t)
        val sh = shoulder(hip, lean)
        return hinge(hip, lean, hanging(sh, lerp(3.4f, 6f, t)), lerp(0f, 46f, t))
    }

    private fun rdlRound(): Pose {
        val hip = v(-12, 48)
        val sh = pol(hip, 82f, 27f)
        return hinge(hip, 76f, hanging(sh, 9f), 70f, neck = 112f, sh = sh, round = 6.5f)
    }

    private fun rdlSquat(): Pose {
        val hip = v(-13, 34)
        val sh = shoulder(hip, 56f)
        return hinge(hip, 56f, hanging(sh, 12f), 26f)
    }

    // ---------- split squat ----------

    /** The toe of the back foot, which stays on the floor. */
    private val SPLIT_TOE = v(-34.2, 0)
    private val SPLIT_FRONT = v(11, Bones.ANKLE)

    private class Split(val hip: Vec, val an: Vec, val back: Vec, val backFoot: Float)

    private fun splitLegs(t: Float): Split {
        val foot = lerp(128f, 150f, t)
        return Split(mix(v(-11.4, 46), v(-11.4, 30.6), t), SPLIT_FRONT, ankleOverToe(SPLIT_TOE, foot), foot)
    }

    private fun splitPose(s: Split, sh: Vec, lean: Float, el: Vec, ha: Vec) = Pose(
        s.hip, knee(s.hip, s.an), s.an, sh, lean, lean * .6f, 0f, el, ha,
        farLeg = FarLeg(knee(s.hip + v(1.4, .4), s.back), s.back, s.backFoot, s.hip + v(1.4, .4)),
    )

    private fun splitSquat(t: Float, lean: Float = 5f): Pose {
        val s = splitLegs(t)
        val sh = shoulder(s.hip, lean)
        val ha = hanging(sh, sh.x + 1f)
        val el = elbow(sh, ha)
        return splitPose(s, sh, lean, el, ha).copy(
            farArm = farArm(sh, el, ha, v(3, .8)),
            db = Dumbbell(ha),
            farDb = Dumbbell(ha + v(3, .8)),
        )
    }

    private val ANCHOR = v(40, 112)

    private fun trxSplit(t: Float): Pose {
        val s = splitLegs(t)
        val sh = shoulder(s.hip, 5f)
        // The strap keeps its length, so the handle travels on a circle below the anchor.
        val top = shoulder(splitLegs(0f).hip, 5f) + v(19, -11)
        val bottom = shoulder(splitLegs(1f).hip, 5f) + v(22, 3)
        val radius = ANCHOR.dist(top)
        val dir = angle(ANCHOR, mix(top, bottom, t))
        val ha = pol(ANCHOR, dir, radius)
        val el = elbow(sh, ha)
        val free = hanging(sh, sh.x + 2f)
        return splitPose(s, sh, 5f, el, ha).copy(
            farArm = farArm(sh, elbow(sh, free), free),
            props = Props.strap(ANCHOR, ha, front = true),
        )
    }

    // ---------- walking lunge ----------

    private fun walkingLunge(t: Float): Pose {
        // First half: the front foot steps forward. Second half: both knees bend, straight down.
        val toe = v(-24, 0)
        val backFoot = if (t < .5f) lerp(90f, 116f, ease(t, .2f, .5f)) else lerp(116f, 150f, ease(t, .5f, 1f))
        val back = ankleOverToe(toe, backFoot)
        val start = ankleOverToe(toe, 90f)
        val step = ease(t, 0f, .5f)
        val front = v(lerp(start.x + 1f, 21f, step), Bones.ANKLE + 9f * kotlin.math.sin(Math.PI.toFloat() * step))
        val hip = if (t < .5f) {
            val mid = v(-6.5, 42.5)
            val a = v(start.x + .5f, 52.3f)
            mix(a, mid, step) + v(0, 2.5 * kotlin.math.sin(Math.PI.toFloat() * step))
        } else {
            mix(v(-6.5, 42.5), v(-1.4, 30.6), ease(t, .5f, 1f))
        }
        val sh = shoulder(hip, 5f)
        val ha = hanging(sh, sh.x + 1f)
        val el = elbow(sh, ha)
        return Pose(
            hip, knee(hip, front), front, sh, 5f, 3f, 0f, el, ha,
            farLeg = FarLeg(knee(hip + v(1.4, .4), back), back, backFoot, hip + v(1.4, .4)),
            farArm = farArm(sh, el, ha, v(3, .8)),
            db = Dumbbell(ha),
            farDb = Dumbbell(ha + v(3, .8)),
        )
    }

    // ---------- step-up ----------

    private const val BOX = 18f

    private fun stepUp(t: Float): Pose {
        val an = v(11, BOX + Bones.ANKLE)
        val rise = ease(t)
        val hip = mix(v(-4, 51.5), v(10.5, BOX + 52.4f), rise)
        val lean = lerp(17f, 3f, rise)
        val sh = shoulder(hip, lean)
        // The trailing foot comes up behind the box, over its edge, and lands on top.
        val from = ankleOverToe(v(-12, 0), 122f)
        val to = v(6, BOX + Bones.ANKLE)
        val over = v(-13, BOX + 24f)
        val back = mix(mix(from, over, t), mix(over, to, t), t)
        val foot = lerp(122f, 90f, ease(t, .5f, 1f))
        val ha = hanging(sh, sh.x + 1.5f)
        val el = elbow(sh, ha)
        return Pose(
            hip, knee(hip, an), an, sh, lean, lean * .6f, 0f, el, ha,
            farLeg = FarLeg(knee(hip + v(1, 0), back), back, foot, hip + v(1, 0)),
            farArm = farArm(sh, el, ha, v(5, 1)),
            db = Dumbbell(ha),
            farDb = Dumbbell(ha + v(5, 1)),
        )
    }

    // ---------- cable pull-through ----------

    private val PULLEY = v(-38, 7)

    private fun pullArms(hip: Vec, sh: Vec, lean: Float, ha: Vec, tilt: Float): Pose {
        val an = v(2, Bones.ANKLE)
        val el = elbow(sh, ha)
        return Pose(
            hip, knee(hip, an), an, sh, lean, lean * .9f, tilt, el, ha,
            farLeg = farLeg(hip, an, o = v(3.4, 1.2)),
            farArm = farArm(sh, el, ha, v(1.4, .5)),
            props = listOf(Props.cable(PULLEY, ha + v(-2, -1)), Props.bar(Role.CABLE, ha + v(-3.5, -1.8), ha, 2.2f)),
        )
    }

    private fun pullThrough(t: Float): Pose {
        val hip = mix(v(1.5, 52.4), v(-13, 46.5), t)
        val lean = lerp(3f, 68f, t)
        val sh = shoulder(hip, lean)
        // Long arms: the hands travel from the front of the hips back between the thighs.
        val dir = lerp(176f, 224f, t)
        return pullArms(hip, sh, lean, pol(sh, dir, 30.2f), lerp(0f, 40f, t))
    }

    private fun pullSquat(): Pose {
        val hip = v(-10, 33)
        val sh = shoulder(hip, 40f)
        return pullArms(hip, sh, 40f, pol(sh, 196f, 30.2f), 20f)
    }

    // ---------- seated leg curl ----------

    private val CURL_HIP = v(-12, 36)

    private fun curlSeat(): List<Prop> {
        val h = CURL_HIP
        return listOf(
            Props.block(Role.METAL, h.x - 1f, 0f, 6f, h.y - 10f),
            Props.block(Role.METAL, h.x - 16f, 0f, 36f, 3f),
            Props.bar(Role.METAL, v(h.x - 6, h.y - 8), v(h.x - 14, h.y + 24), 3f),
            Props.bar(Role.PAD, v(h.x - 9, h.y + 1), v(h.x - 13.5f, h.y + 25), 5.5f),
            Props.block(Role.PAD, h.x - 8f, h.y - 11.5f, 26f, 5f, 2.4f),
        )
    }

    private fun legCurl(t: Float, lift: Float = 0f): Pose {
        val hip = CURL_HIP + v(0, lift)
        val kn = pol(hip, 89f - lift, Bones.THIGH)
        val shin = lerp(101f, 196f, t)
        val an = pol(kn, shin, Bones.SHIN)
        val sh = shoulder(hip, -9f)
        val ha = CURL_HIP + v(6, 1.5)
        val el = elbow(sh, ha)
        val roller = pol(pol(kn, shin, Bones.SHIN - 3.5f), shin + 90, 5.6f)
        val foot = shin - 88
        return Pose(
            hip, kn, an, sh, -9f, -2f, 0f, el, ha, foot,
            farLeg = FarLeg(kn + v(2.6, 1.2), an + v(2.6, 1.2), foot, hip + v(2.6, 1.2)),
            farArm = farArm(sh, el, ha, v(2, .6)),
            props = listOf(
                Props.bar(Role.METAL, CURL_HIP + v(Bones.THIGH, -1), roller, 2.6f),
                Props.disc(Role.PAD, roller, 3.8f),
                Props.disc(Role.METAL, CURL_HIP + v(Bones.THIGH, -1), 2.2f),
                Props.bar(Role.METAL, ha, CURL_HIP + v(4, -8), 2f),
                Props.disc(Role.PAD, ha, 2f, front = true),
                // The thigh pad sits just above the knees.
                Props.bar(Role.PAD, CURL_HIP + v(15.5, 8.2), CURL_HIP + v(21.5, 8), 5f, front = true),
                Props.bar(Role.METAL, CURL_HIP + v(21.5, 8.5), CURL_HIP + v(29, 13), 2.4f, front = true),
            ),
        )
    }

    // ---------- leg press ----------

    private val PRESS_HIP = v(-15, 25)
    private const val PUSH = 68f

    private fun pressSeat(): List<Prop> {
        val h = PRESS_HIP
        return listOf(
            Props.block(Role.METAL, h.x - 20f, 0f, 68f, 3.5f),
            Props.bar(Role.METAL, v(h.x - 4, h.y - 8), v(h.x - 6, 2), 4f),
            Props.bar(Role.METAL, v(h.x - 8, h.y - 6), v(h.x - 23, h.y + 15), 3f),
            Props.bar(Role.METAL, v(24, 3), v(40, 22), 3.5f),
            Props.bar(Role.PAD, v(h.x - 7.5f, h.y - 3), v(h.x - 25.5f, h.y + 18.5f), 6f),
            Props.bar(Role.PAD, v(h.x - 6, h.y - 8), v(h.x + 9, h.y - 8), 5f),
        )
    }

    private fun legPress(t: Float, reach: Float = 45.6f): Pose {
        val hip = PRESS_HIP
        val an = pol(hip, PUSH, lerp(reach, 33.5f, t))
        val sh = shoulder(hip, -40f)
        val ha = hip + v(2, 0)
        val el = elbow(sh, ha)
        val foot = PUSH - 90
        // The platform lies flat against the soles.
        val face = pol(an, PUSH, 6.4f)
        val top = pol(face, PUSH - 90, 13f)
        val low = pol(face, PUSH + 90, 9f)
        return Pose(
            hip, knee(hip, an), an, sh, -40f, -18f, -8f, el, ha, foot,
            farLeg = farLeg(hip, an, foot, v(1, 2.6)),
            farArm = farArm(sh, el, ha, v(2, .8)),
            props = listOf(
                Props.bar(Role.METAL, pol(face, PUSH, 2f), v(38, 20), 3f),
                Props.bar(Role.PAD, low, top, 3.4f),
                Props.disc(Role.PAD, ha, 2f, front = true),
            ),
        )
    }
}

package com.akash.agni.figure

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sin

/**
 * The upper body and anti-rotation moves. He copies these without a trainer, so every position keeps the
 * bone lengths, keeps hands on the handle and feet planted, and keeps the neck neutral. The mistakes are
 * drawn only where a side view shows them honestly.
 */
internal object PosesUpper {
    private val all: Map<String, () -> Motion> = mapOf(
        "lat_pulldown" to ::latPulldown,
        "band_pulldown" to ::bandPulldown,
        "chest_supported_row" to ::chestSupportedRow,
        "db_row" to ::dumbbellRow,
        "trx_row" to ::trxRow,
        "cable_row" to ::cableRow,
        "db_bench" to ::dumbbellBench,
        "machine_chest_press" to ::machineChestPress,
        "incline_pushup" to ::inclinePushup,
        "knee_pushup" to ::kneePushup,
        "pushup" to ::pushup,
        "db_shoulder_press" to ::dumbbellShoulderPress,
        "machine_shoulder_press" to ::machineShoulderPress,
        "pallof_press" to ::pallofPress,
    )

    val ids: Set<String> get() = all.keys

    fun motion(exerciseId: String): Motion? = all[exerciseId]?.invoke()

    // --- shared pieces ---

    private fun seatHip() = v(0, 30)

    private fun shoulder(hip: Vec, lean: Float) = pol(hip, lean, Bones.TORSO)

    private fun elbow(sh: Vec, ha: Vec) = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1)

    /** A point in the torso's own frame: [up] from the hip along the spine, [forward] of it. */
    private fun onTorso(hip: Vec, lean: Float, up: Float, forward: Float) =
        pol(pol(hip, lean, up), lean + 90, forward)

    /** Both sides do the same, so the far limbs are the near ones shifted a little and both can be read. */
    private fun Pose.twin(dx: Float, dy: Float): Pose {
        val o = v(dx, dy)
        return copy(
            farLeg = farLeg ?: FarLeg(kn + o, an + o, foot, hip + o),
            farArm = farArm ?: FarArm(el!! + o, ha!! + o, sh + o),
            farDb = farDb ?: db?.let { Dumbbell(it.c + o, it.deg, it.size) },
        )
    }

    private fun post(x: Float, height: Float) = listOf(
        Props.block(Role.METAL, x - 1.8f, 0f, 3.6f, height, 1f),
        Props.block(Role.METAL, x - 7f, 0f, 14f, 2.4f, 1f),
    )

    /** A padded seat on one leg. */
    private fun seat(x0: Float, x1: Float, top: Float) = listOf(
        Props.bar(Role.METAL, v((x0 + x1) / 2, top - 4), v((x0 + x1) / 2, 1.5f), 3f),
        Props.block(Role.METAL, x0, 0f, x1 - x0, 2.4f, 1f),
        Props.block(Role.PAD, x0, top - 4.6f, x1 - x0, 4.6f, 2.2f),
    )

    /** Thighs level on a seat, shins down, feet flat. */
    private fun seated(hip: Vec, lean: Float, ha: Vec, neck: Float, tilt: Float): Pose {
        val sh = shoulder(hip, lean)
        val kn = pol(hip, 93f, Bones.THIGH)
        return Pose(hip, kn, pol(kn, 177f, Bones.SHIN), sh, lean, neck, tilt, elbow(sh, ha), ha)
    }

    private val wide = ViewBox(-60f, -125f, 120f, 131f)

    // --- pulling ---

    private fun latPose(t: Float, rocking: Boolean = false): Pose {
        val lean = if (rocking) lerp(-4f, -34f, t) else lerp(-3f, -11f, t)
        val top = shoulder(seatHip(), -3f) + v(12.5, 27)
        val bottom = shoulder(seatHip(), if (rocking) -34f else -11f) + if (rocking) v(12, -9) else v(9.5, -6.5)
        val ha = mix(top, bottom, t) + v(1.5f * sin(PI.toFloat() * t), 0)
        val pulley = v(ha.x + .5f, 108.5f)
        val p = seated(seatHip(), lean, ha, lean * .5f + 3, lean * .3f).twin(2.4f, .8f)
        return p.copy(
            props = listOf(
                Props.bar(Role.METAL, v(38, 111), v(pulley.x, 111f), 3f),
                Props.disc(Role.PAD, pulley, 2.6f),
                Props.cable(pulley, ha),
                Props.disc(Role.PAD, ha, 1.9f, front = true),
            ),
        )
    }

    private fun latPulldown() = Motion(
        pose = { latPose(it) },
        startLabel = "Arms long",
        endLabel = "Bar to upper chest",
        props = post(38f, 112f) + seat(-9f, 11f, 23.8f) + listOf(
            Props.bar(Role.METAL, v(38, 39.5f), v(18, 39.5f), 2.4f, front = true),
            Props.disc(Role.PAD, v(17.5f, 39.5f), 4f, front = true),
        ),
        mistakes = listOf(Mistake("Rocking back", latPose(1f, rocking = true))),
        viewBox = wide,
    )

    private fun bandAnchor() = v(33, 112)

    private fun bandPose(t: Float, leaning: Boolean = false): Pose {
        val kn = v(2, 4.2f)
        val hip = pol(kn, if (leaning) 8f else -1f, Bones.THIGH)
        val lean = if (leaning) lerp(2f, -24f, t) else lerp(5f, 2f, t)
        val sh = shoulder(hip, lean)
        val ha = mix(sh + v(15, 25.5f), sh + v(if (leaning) 13f else 9.5f, -4), t) + v(sin(PI.toFloat() * t), 0)
        val an = pol(kn, 270.6f, Bones.SHIN)
        val p = Pose(hip, kn, an, sh, lean, lean * .6f + 2, lean * .4f, elbow(sh, ha), ha, foot = 270f).twin(2.6f, .8f)
        return p.copy(
            props = listOf(
                Props.band(bandAnchor(), p.farArm!!.ha),
                Props.band(bandAnchor(), ha, front = true),
                Props.disc(Role.PAD, ha, 1.5f, front = true),
            ),
        )
    }

    private fun bandPulldown() = Motion(
        pose = { bandPose(it) },
        startLabel = "Arms long",
        endLabel = "Elbows to your sides",
        props = post(38f, 116f) + Props.bar(Role.METAL, v(38, 112), bandAnchor(), 2.4f) + Props.mat(-24f, 31f),
        mistakes = listOf(Mistake("Leaning back", bandPose(1f, leaning = true))),
        viewBox = wide,
    )

    private fun inclineHip() = v(-6, 42)
    private const val INCLINE_LEAN = 54f

    private fun inclineRowPose(t: Float, lifting: Boolean = false): Pose {
        val hip = inclineHip()
        val lean = if (lifting) 32f else INCLINE_LEAN
        val sh = shoulder(hip, lean)
        val an = v(-27, Bones.ANKLE)
        val ha = mix(sh + v(.8f, -30.1f), sh + v(-13.5f, -15), t)
        val kn = ik(hip, an, Bones.THIGH, Bones.SHIN, -1)
        return Pose(hip, kn, an, sh, lean, lean + 4, lean + 10, elbow(sh, ha), ha, db = Dumbbell(ha)).twin(2.6f, 1f)
    }

    private fun chestSupportedRow(): Motion {
        val low = onTorso(inclineHip(), INCLINE_LEAN, 0f, 10.6f)
        val high = onTorso(inclineHip(), INCLINE_LEAN, 32f, 10.6f)
        val front = mix(low, high, .75f)
        val back = mix(low, high, .12f)
        return Motion(
            pose = { inclineRowPose(it) },
            startLabel = "Arms hang",
            endLabel = "Elbows to your hips",
            props = listOf(
                Props.bar(Role.METAL, front, v(front.x + 5, 1.4f), 2.8f),
                Props.bar(Role.METAL, back, v(back.x - 1, 1.4f), 2.8f),
                Props.bar(Role.METAL, v(back.x - 6, 1.4f), v(front.x + 10, 1.4f), 2.6f),
                Props.bar(Role.PAD, low, high, 5.6f),
            ),
            mistakes = listOf(Mistake("Chest leaves the pad", inclineRowPose(1f, lifting = true))),
            viewBox = wide,
        )
    }

    private fun dbRowPose(t: Float, curling: Boolean = false, rounded: Boolean = false): Pose {
        val hip = v(-12, 52)
        val lean = 80f
        val sh = shoulder(hip, lean)
        val an = v(-17, Bones.ANKLE)
        // the other knee and hand rest on the bench
        val farHip = hip + v(2, 0)
        val farKnee = pol(farHip, 174f, Bones.THIGH)
        val farShoulder = sh + v(1.5f, .6f)
        val farHand = farShoulder + v(4, -30)
        val curlElbow = pol(sh, lerp(178f, 188f, t), Bones.UPPER_ARM)
        val ha = if (curling) pol(curlElbow, lerp(178f, 62f, t), Bones.FOREARM) else mix(sh + v(1, -30), sh + v(-14, -13), t)
        return Pose(
            hip, ik(hip, an, Bones.THIGH, Bones.SHIN, -1), an, sh, lean,
            neck = if (rounded) 100f else 80f,
            tilt = if (rounded) 115f else 74f,
            el = if (curling) curlElbow else elbow(sh, ha), ha = ha, db = Dumbbell(ha),
            farLeg = FarLeg(farKnee, pol(farKnee, 268f, Bones.SHIN), 250f, farHip),
            farArm = FarArm(elbow(farShoulder, farHand), farHand, farShoulder),
            round = if (rounded) 4.5f else 0f,
        )
    }

    private fun dumbbellRow() = Motion(
        pose = { dbRowPose(it) },
        startLabel = "Arm straight",
        endLabel = "Elbow to your hip",
        props = Props.bench(-29f, dbRowPose(0f).farArm!!.ha.y - 2.4f, 54f),
        mistakes = listOf(
            Mistake("Back rounds", dbRowPose(.5f, rounded = true)),
            Mistake("Curling the weight", dbRowPose(1f, curling = true)),
        ),
        viewBox = wide,
    )

    private fun trxFeet() = v(22, 6)
    private fun trxAnchor() = v(30, 118)

    private fun trxPose(t: Float, sagging: Boolean = false): Pose {
        // one straight line from the heels, which tips up as he pulls
        val feet = trxFeet()
        val line = lerp(-48f, -27f, t)
        val hip = if (sagging) pol(feet, line - 13 * (1 - t * .3f), Bones.SHIN + Bones.THIGH - 2)
        else pol(feet, line, Bones.SHIN + Bones.THIGH - .05f)
        val knee = if (sagging) ik(hip, feet, Bones.THIGH, Bones.SHIN, -1) else pol(feet, line, Bones.SHIN)
        val lean = if (sagging) line + 9 else line
        val sh = shoulder(hip, lean)
        val anchor = trxAnchor()
        val long = sh + (anchor - sh) * (30.2f / anchor.dist(sh))
        val ha = mix(long, onTorso(hip, lean, 18f, 10.5f), t)
        val p = Pose(hip, knee, feet, sh, lean, lean + 10, lean + 14, elbow(sh, ha), ha, foot = 52f).twin(2.2f, 1f)
        return p.copy(props = listOf(Props.cable(anchor, p.farArm!!.ha)) + Props.strap(anchor, ha, front = true))
    }

    private fun trxRow() = Motion(
        pose = { trxPose(it) },
        startLabel = "Arms straight",
        endLabel = "Chest to your hands",
        props = post(46f, 121f) + Props.bar(Role.METAL, v(46, 118), trxAnchor(), 2.6f),
        mistakes = listOf(Mistake("Hips drop", trxPose(.6f, sagging = true))),
        viewBox = ViewBox(-64f, -128f, 124f, 134f),
    )

    private fun rowPulley() = v(44, 31)

    private fun cableRowPose(t: Float, swinging: Boolean = false, rounded: Boolean = false): Pose {
        val hip = v(-14, 22)
        val an = v(27.5f, 17)
        val lean = when {
            swinging -> lerp(32f, -22f, t)
            rounded -> 24f
            else -> lerp(6f, -3f, t)
        }
        val sh = shoulder(hip, lean)
        val ha = mix(sh + v(28, -11), onTorso(hip, -3f, 13f, 9.5f), t)
        val p = Pose(
            hip, ik(hip, an, Bones.THIGH, Bones.SHIN, -1), an, sh, lean,
            neck = if (rounded) 48f else lean * .3f + 2,
            tilt = if (rounded) 40f else if (swinging) lean * .2f + 4 else 2f,
            el = elbow(sh, ha), ha = ha, foot = 14f, round = if (rounded) 4.5f else 0f,
        ).twin(2.2f, 1f)
        return p.copy(props = listOf(Props.cable(rowPulley(), ha), Props.disc(Role.METAL, ha, 1.8f, front = true)))
    }

    private fun cableRow() = Motion(
        pose = { cableRowPose(it) },
        startLabel = "Arms straight",
        endLabel = "Handle to your ribs",
        props = Props.bench(-25f, 15.5f, 29f) + Props.cableStack(50f, rowPulley().y, 50f, -1f) + listOf(
            Props.bar(Role.METAL, v(6, 12), v(33, 12), 3f),
            Props.bar(Role.PAD, v(34.2f, 9), v(32.2f, 28), 3.6f),
        ),
        mistakes = listOf(
            Mistake("Back rounds", cableRowPose(0f, rounded = true)),
            Mistake("Swinging", cableRowPose(1f, swinging = true)),
        ),
        viewBox = wide,
    )

    // --- pressing ---

    private fun benchPose(t: Float): Pose {
        val hip = v(8, 29)
        val sh = shoulder(hip, -90f)
        val an = v(29, Bones.ANKLE)
        val ha = mix(sh + v(12.5f, 9.5f), sh + v(1.5f, 30), t) + v(1.5f * sin(PI.toFloat() * t), 0)
        val kn = ik(hip, an, Bones.THIGH, Bones.SHIN, -1)
        return Pose(hip, kn, an, sh, -90f, -90f, -90f, elbow(sh, ha), ha, db = Dumbbell(ha)).twin(2f, 1.4f)
    }

    private fun dumbbellBench() = Motion(
        pose = { benchPose(it) },
        startLabel = "Weights at chest",
        endLabel = "Arms straight",
        props = Props.bench(-35f, 22.3f, 47f),
        viewBox = wide,
    )

    /** A machine's lever turns on a fixed pivot, so the handle moves on an arc from [a] to [b]. */
    private fun onArc(t: Float, pivot: Vec, a: Vec, b: Vec): Vec {
        val from = atan2(a.x - pivot.x, a.y - pivot.y)
        var turn = atan2(b.x - pivot.x, b.y - pivot.y) - from
        if (turn > PI) turn -= (2 * PI).toFloat()
        if (turn < -PI) turn += (2 * PI).toFloat()
        return pol(pivot, (from + turn * t) / DEG, pivot.dist(a))
    }

    private fun chestStart() = shoulder(seatHip(), -4f) + v(9, -9.5f)
    private fun chestEnd() = shoulder(seatHip(), -4f) + v(29.4f, -7)

    /** Above the seat, at the same distance from both ends of the press. */
    private fun chestPivot(): Vec {
        val m = mix(chestStart(), chestEnd(), .5f)
        val d = chestEnd() - chestStart()
        val k = (chestStart().y + 52 - m.y) / d.x
        return v(m.x - d.y * k, m.y + d.x * k)
    }

    private fun lever(pivot: Vec, p: Pose) = listOf(
        Props.bar(Role.METAL, pivot, p.farArm!!.ha, 2.2f),
        Props.bar(Role.METAL, pivot, p.ha!!, 2.6f, front = true),
        Props.disc(Role.PAD, pivot, 2.8f, front = true),
        Props.disc(Role.PAD, p.ha, 2f, front = true),
    )

    /** A seat with an upright back rest, leaning very slightly back. */
    private fun chair(padFrom: Float, padTo: Float) = listOf(
        Props.block(Role.METAL, -17f, 0f, 34f, 2.4f, 1f),
        Props.bar(Role.METAL, v(-13, 1), onTorso(seatHip(), -4f, 8f, -12f), 3f),
    ) + seat(-9f, 11f, 23.8f) +
        Props.bar(Role.PAD, onTorso(seatHip(), -4f, padFrom, -9.6f), onTorso(seatHip(), -4f, padTo, -9.6f), 5f)

    private fun chestPressPose(t: Float, headForward: Boolean = false): Pose {
        val pivot = chestPivot()
        val ha = onArc(t, pivot, chestStart(), chestEnd())
        val p = seated(seatHip(), -4f, ha, if (headForward) 34f else -1.2f, if (headForward) 16f else 0f)
            .twin(2.4f, .9f)
        return p.copy(props = lever(pivot, p))
    }

    private fun machineChestPress(): Motion {
        val pivot = chestPivot()
        return Motion(
            pose = { chestPressPose(it) },
            startLabel = "Handles at chest",
            endLabel = "Arms straight",
            props = chair(3f, 31f) + listOf(
                Props.bar(Role.METAL, v(-13, 8), v(-13f, pivot.y), 3f),
                Props.bar(Role.METAL, v(-13f, pivot.y), pivot, 3f),
            ),
            mistakes = listOf(Mistake("Head pushes forward", chestPressPose(1f, headForward = true))),
            viewBox = wide,
        )
    }

    /** Arched: the hips slide forward and the lower back leaves the pad. */
    private fun pressHip(arched: Boolean) = if (arched) v(8, 30) else seatHip()

    private fun dbShoulderPose(t: Float, arched: Boolean = false): Pose {
        val hip = pressHip(arched)
        val lean = if (arched) lerp(-12f, -18f, t) else -4f
        val sh = shoulder(hip, lean)
        val start = sh + v(11, 8)
        val end = sh + v(if (arched) -2f else 1.5f, 29.9f)
        // out around the face first, then in over the shoulders
        val ha = v(lerp(start.x, end.x, t * t), lerp(start.y, end.y, t))
        return seated(hip, lean, ha, if (arched) 8f else 0f, 0f).copy(db = Dumbbell(ha)).twin(2.4f, .9f)
    }

    private fun dumbbellShoulderPress() = Motion(
        pose = { dbShoulderPose(it) },
        startLabel = "Weights at ears",
        endLabel = "Overhead",
        props = chair(2f, 32f),
        mistakes = listOf(Mistake("Back arches", dbShoulderPose(1f, arched = true))),
        viewBox = wide,
    )

    private fun overStart() = shoulder(seatHip(), -4f) + v(11, 7)
    private fun overEnd() = shoulder(seatHip(), -4f) + v(3, 29.2f)

    /** Behind the seat, at the same distance from both ends of the press. */
    private fun overPivot(): Vec {
        val m = mix(overStart(), overEnd(), .5f)
        val d = overEnd() - overStart()
        val x = -24f
        return v(x, m.y + d.x * ((x - m.x) / -d.y))
    }

    private fun machineShoulderPose(t: Float, arched: Boolean = false): Pose {
        val hip = pressHip(arched)
        val lean = if (arched) lerp(-12f, -15f, t) else -4f
        val pivot = overPivot()
        val ha = onArc(t, pivot, overStart(), overEnd())
        val p = seated(hip, lean, ha, if (arched) 8f else 0f, 0f).twin(2.4f, .9f)
        return p.copy(props = lever(pivot, p))
    }

    private fun machineShoulderPress(): Motion {
        val pivot = overPivot()
        return Motion(
            pose = { machineShoulderPose(it) },
            startLabel = "Handles at ears",
            endLabel = "Overhead",
            props = listOf(
                Props.block(Role.METAL, -30f, 0f, 47f, 2.4f, 1f),
                Props.bar(Role.METAL, v(pivot.x, 1f), pivot, 3.2f),
                Props.bar(Role.METAL, v(pivot.x, 14f), onTorso(seatHip(), -4f, 8f, -11f), 3f),
            ) + chair(2f, 32f),
            mistakes = listOf(Mistake("Back arches", machineShoulderPose(1f, arched = true))),
            viewBox = wide,
        )
    }

    // --- push-ups ---

    /** Where the toes rest in a full push-up. */
    private fun toes() = v(-38, 11)
    private const val LEG = Bones.SHIN + Bones.THIGH
    private const val BENCH_TOP = 26f

    /** The angle from upright at which a straight body of length [body] from height [from] reaches height [to]. */
    private fun angle(from: Float, body: Float, to: Float) = acos((to - from) / body) / DEG

    private class Press(val line: Float, val hand: Vec)

    /** The body's angle at [t], and where the hands stay: [handAhead] of the shoulders at the top. */
    private fun press(t: Float, pivot: Vec, body: Float, top: Float, bottom: Float, handY: Float, handAhead: Float): Press {
        val up = angle(pivot.y, body, top)
        val x = pivot.x + sin(up * DEG) * body + handAhead
        return Press(lerp(up, angle(pivot.y, body, bottom), t), v(x, handY))
    }

    private fun prone(hip: Vec, knee: Vec, an: Vec, lean: Float, hand: Vec, foot: Float, headDrops: Boolean): Pose {
        val sh = shoulder(hip, lean)
        return Pose(
            hip, knee, an, sh, lean,
            neck = lean + if (headDrops) 14 else 2,
            tilt = lean + if (headDrops) 40 else 4,
            el = elbow(sh, hand), ha = hand, foot = foot,
        ).twin(-2.6f, .6f)
    }

    /** A push-up on the toes. [sag] is the leg and torso angle when the hips drop out of the line. */
    private fun toePush(p: Press, foot: Float, sag: Pair<Float, Float>?, headDrops: Boolean): Pose {
        val legs = sag?.first ?: p.line
        val knee = pol(toes(), legs, Bones.SHIN)
        return prone(pol(knee, legs, Bones.THIGH), knee, toes(), sag?.second ?: p.line, p.hand, foot, headDrops)
    }

    private fun pushupPose(t: Float, sag: Boolean = false, headDrops: Boolean = false) = toePush(
        press(t, toes(), LEG + Bones.TORSO, 32.8f, 13f, 2.7f, 2f), 178f,
        if (sag) lerp(88f, 95f, t) to lerp(56f, 73f, t) else null, headDrops,
    )

    private fun inclinePose(t: Float, sag: Boolean = false, headDrops: Boolean = false) = toePush(
        press(t, toes(), LEG + Bones.TORSO, 58.6f, 39.5f, BENCH_TOP + 2.6f, 4.3f), 150f,
        if (sag) lerp(66f, 85f, t) to lerp(30f, 50f, t) else null, headDrops,
    )

    private fun kneeSpot() = v(-20, 4.2f)

    private fun kneePose(t: Float, sag: Boolean = false, headDrops: Boolean = false): Pose {
        val knee = kneeSpot()
        val p = press(t, knee, Bones.THIGH + Bones.TORSO, 32.8f, 13f, 2.7f, 3.5f)
        val hip = pol(knee, if (sag) lerp(78f, 89f, t) else p.line, Bones.THIGH)
        val lean = if (sag) lerp(42f, 68f, t) else p.line
        return prone(hip, knee, pol(knee, 302f, Bones.SHIN), lean, p.hand, 250f, headDrops)
    }

    private fun pushMistakes(pose: (Float, Boolean, Boolean) -> Pose) = listOf(
        Mistake("Hips sag", pose(.4f, true, false)),
        Mistake("Head drops", pose(.6f, false, true)),
    )

    private fun inclinePushup() = Motion(
        pose = { inclinePose(it) },
        startLabel = "Arms straight",
        endLabel = "Chest to the edge",
        props = Props.bench(inclinePose(0f).ha!!.x - 1, BENCH_TOP, 18f),
        mistakes = pushMistakes { t, sag, head -> inclinePose(t, sag, head) },
        viewBox = wide,
    )

    private fun kneePushup() = Motion(
        pose = { kneePose(it) },
        startLabel = "Arms straight",
        endLabel = "Chest low",
        props = Props.mat(-48f, 88f),
        mistakes = pushMistakes { t, sag, head -> kneePose(t, sag, head) },
        viewBox = wide,
    )

    private fun pushup() = Motion(
        pose = { pushupPose(it) },
        startLabel = "Arms straight",
        endLabel = "Chest low",
        props = Props.mat(-48f, 96f),
        mistakes = pushMistakes { t, sag, head -> pushupPose(t, sag, head) },
        viewBox = ViewBox(-55f, -112f, 120f, 118f),
    )

    // --- anti-rotation ---

    /**
     * A small view from above. The cable pulls from the side, which a side view cannot show, and without
     * this it would look like a press with the machine behind him.
     */
    private fun fromAbove(out: Float): List<Prop> {
        val c = v(-36, 104)
        val hand = c + v(3 + out * .4f, 0)
        val stack = v(hand.x, c.y - 14)
        return listOf(
            Props.block(Role.SLEEVE, c.x - 13, c.y - 20, 40f, 34f, 4f),
            Props.bar(Role.SHORT_FAR, hand, stack, 1f),
            Props.block(Role.SHORT_FAR, stack.x - 4, stack.y - 4, 8f, 4f, 1f),
            Props.bar(Role.SHORT, c + v(0, 7), c + v(0, -7), 5f),
            Props.bar(Role.SKIN, c + v(0, 7), hand, 2f),
            Props.bar(Role.SKIN, c + v(0, -7), hand, 2f),
            Props.disc(Role.HAIR, c + v(.6f, 0), 3.6f),
            Props.disc(Role.SHOE_FAR, hand, 1.6f),
        )
    }

    private fun pallofPose(t: Float, leaning: Boolean = false): Pose {
        val hip = v(if (leaning) lerp(-1f, 4f, t) else -1f, 51.6f)
        val lean = if (leaning) lerp(3f, 13f, t) else 2f
        val sh = shoulder(hip, lean)
        val an = v(0, Bones.ANKLE)
        val ha = mix(sh + v(9.5f, -9), sh + v(29.3f, -7), t)
        val kn = ik(hip, an, Bones.THIGH, Bones.SHIN, -1)
        val neck = if (leaning) lean + 6 else lean * .6f
        val p = Pose(hip, kn, an, sh, lean, neck, 0f, elbow(sh, ha), ha).twin(3.4f, 1.1f)
        val pulley = v(6f, sh.y - 9)
        return p.copy(
            props = listOf(Props.cable(pulley, p.farArm!!.ha), Props.disc(Role.PAD, ha, 2.2f, front = true)) +
                fromAbove(abs(ha.x - sh.x)),
        )
    }

    private fun pallofPress(): Motion {
        val pulleyY = pallofPose(0f).sh.y - 9
        return Motion(
            pose = { pallofPose(it) },
            startLabel = "Hands at chest",
            endLabel = "Arms out, no turning",
            props = Props.cableStack(0f, pulleyY, pulleyY + 16),
            mistakes = listOf(Mistake("Leaning away", pallofPose(1f, leaning = true))),
            viewBox = wide,
        )
    }
}

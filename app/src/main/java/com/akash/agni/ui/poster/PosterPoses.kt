package com.akash.agni.ui.poster

import com.akash.agni.data.DayKind
import com.akash.agni.figure.Bones
import com.akash.agni.figure.Dumbbell
import com.akash.agni.figure.FarArm
import com.akash.agni.figure.FarLeg
import com.akash.agni.figure.Pose
import com.akash.agni.figure.Prop
import com.akash.agni.figure.Props
import com.akash.agni.figure.Role
import com.akash.agni.figure.ViewBox
import com.akash.agni.figure.ik
import com.akash.agni.figure.pol
import com.akash.agni.figure.v

/**
 * The fixed pictures of the design (design/work/fig.js): one for each kind of day, plus standing and cheering.
 * How an exercise moves comes from the shared figure engine instead.
 */
object PosterPoses {
    private const val S = Bones.SHIN
    private const val T = Bones.THIGH

    /** Bottom of a goblet squat. */
    val squat: Pose by lazy {
        val an = v(0, 5)
        val hip = v(-15.5, 29.2)
        val lean = 29f
        val kn = ik(hip, an, T, S, -1)
        val sh = pol(hip, lean, Bones.TORSO)
        val c = pol(sh, lean + 168, 7.5f) + pol(v(0, 0), lean + 90, 12.4f)
        val ha = c + v(-1.5, 2.2)
        val o = v(3.4, 1.2)
        Pose(
            hip, kn, an, sh, lean, lean * .6f, 9f, ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1), ha,
            db = Dumbbell(c + v(.2, -2.6), lean * .4f, 1.05f),
            farLeg = FarLeg(kn + o, an + o, hip = hip + v(1.4, .4)),
        )
    }

    /** Top of a one-arm row, on [bench]. */
    val row: Pose by lazy {
        val hip = v(-13, 52)
        val lean = 80f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(-19, 5)
        val ha = v(sh.x - 14.5f, sh.y - 9.5f)
        val fh = v(sh.x + 6, 26.5)
        Pose(
            hip, ik(hip, an, T, S, -1), an, sh, lean, 78f, 58f, ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1), ha,
            db = Dumbbell(ha),
            farLeg = FarLeg(v(-7, 29.5), v(-29, 28), 170f, hip + v(3, 0)),
            farArm = FarArm(ik(sh + v(2, 1), fh, Bones.UPPER_ARM, Bones.FOREARM, 1), fh),
        )
    }

    /** Stepping onto [box] with dumbbells. */
    val stepUp: Pose by lazy {
        val t = .35f
        val an = v(11, 35)
        val hip = v(-3 + 11 * t, 57 + 23 * t)
        val lean = 16 - 12 * t
        val sh = pol(hip, lean, Bones.TORSO)
        val fan = v(-17 + 20 * t, 8.4f + 37.6f * t)
        val ha = v(sh.x + 1.5f, sh.y - 30)
        val el = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, -1)
        Pose(
            hip, ik(hip, an, T, S, -1), an, sh, lean, lean * .7f, 6 - 6 * t, el, ha, db = Dumbbell(ha),
            farLeg = FarLeg(ik(hip + v(1, 0), fan, T, S, -1), fan, 122 - 26 * t),
            farArm = FarArm(el + v(4, 1), ha + v(6, 1.2)), farDb = Dumbbell(ha + v(6, 1.2)),
        )
    }

    val walk: Pose by lazy {
        val hip = v(0, 51.6)
        val lean = 7f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(15, 8)
        val fan = v(-17, 11.5)
        val el = pol(sh, 205f, Bones.UPPER_ARM)
        val fel = pol(sh, 146f, Bones.UPPER_ARM)
        Pose(
            hip, ik(hip, an, T, S, -1), an, sh, lean, 5f, 2f, el, pol(el, 112f, Bones.FOREARM), 76f,
            farLeg = FarLeg(ik(hip, fan, T, S, -1), fan, 128f), farArm = FarArm(fel, pol(fel, 58f, Bones.FOREARM)),
        )
    }

    /** Sitting on the floor. */
    val rest: Pose by lazy {
        val hip = v(-6, 7.4)
        val lean = -24f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(20, 5)
        val fan = v(40, 6.2)
        val ha = v(-27, 2.6)
        val fha = v(9, 30.5)
        Pose(
            hip, ik(hip, an, T, S, -1), an, sh, lean, -14f, -6f, ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, -1), ha,
            farLeg = FarLeg(ik(hip, fan, T, S, -1), fan, 18f),
            farArm = FarArm(ik(sh, fha, Bones.UPPER_ARM, Bones.FOREARM, 1), fha),
        )
    }

    val stand: Pose by lazy {
        val an = v(0, 5)
        val hip = v(-.5, 52.4)
        val lean = 2f
        val sh = pol(hip, lean, Bones.TORSO)
        val ha = v(sh.x + 2, sh.y - 30)
        Pose(
            hip, ik(hip, an, T, S, -1), an, sh, lean, 1f, 0f, ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, -1), ha,
            farLeg = FarLeg(ik(hip, v(3, 6), T, S, -1), v(3, 6)),
        )
    }

    /** Both arms up, for a finished workout. */
    val cheer: Pose by lazy {
        val an = v(0, 5)
        val hip = v(0, 52.4)
        val sh = pol(hip, 1f, Bones.TORSO)
        val el = pol(sh, -34f, Bones.UPPER_ARM)
        val far = sh + v(1.5, 0)
        val fel = pol(far, 44f, Bones.UPPER_ARM)
        val kn = ik(hip, an, T, S, -1)
        Pose(
            hip, kn, an, sh, 1f, 1f, -12f, el, pol(el, -14f, Bones.FOREARM),
            farLeg = FarLeg(kn + v(3, 1), v(3.2, 6), hip = hip + v(1, 0)),
            farArm = FarArm(fel, pol(fel, 20f, Bones.FOREARM), far),
        )
    }

    val bench: List<Prop> by lazy { Props.bench(-16f, 25f, 40f) }
    val box: List<Prop> by lazy { listOf(Props.block(Role.BOX, -1f, 0f, 32f, 30f, .1f)) }

    fun of(kind: DayKind): Pose = when (kind) {
        DayKind.LEGS -> squat
        DayKind.UPPER -> row
        DayKind.FULL -> stepUp
        DayKind.WALK -> walk
        DayKind.REST -> rest
    }

    /** The equipment of [of]. */
    fun propsOf(kind: DayKind): List<Prop> = when (kind) {
        DayKind.UPPER -> bench
        DayKind.FULL -> box
        else -> emptyList()
    }

    /** The part of the figure's space that the small stick figure of [kind] fills. */
    fun glyphBox(kind: DayKind): ViewBox = when (kind) {
        DayKind.LEGS -> ViewBox(-42f, -92f, 88f, 96f)
        DayKind.UPPER -> ViewBox(-46f, -82f, 90f, 90f)
        DayKind.FULL -> ViewBox(-52f, -122f, 112f, 126f)
        DayKind.WALK -> ViewBox(-50f, -106f, 104f, 112f)
        DayKind.REST -> ViewBox(-40f, -74f, 90f, 90f)
    }
}

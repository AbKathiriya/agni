package com.akash.agni.figure

import java.io.File

/** The poses of the design prototype (design/work/fig.js), kept to compare the Kotlin port with it. */
object PrototypePoses {
    private const val S = Bones.SHIN
    private const val T = Bones.THIGH

    fun squat(t: Float, bad: Boolean = false): Pose {
        val an = v(0, 5)
        val hip = mix(v(-.5, 52.6), if (bad) v(-15, 34) else v(-15.5, 29.2), t)
        val lean = lerp(3f, if (bad) 52f else 29f, t)
        val kn = ik(hip, an, T, S, -1)
        val sh = pol(hip, lean, Bones.TORSO)
        val c = pol(sh, lean + 168, 7.5f) + pol(v(0, 0), lean + 90, 12.4f)
        val ha = c + v(-1.5, 2.2)
        val el = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1)
        val o = v(3.4, 1.2)
        return Pose(hip, kn, an, sh, lean, lean * .6f, lerp(0f, if (bad) 30f else 9f, t), el, ha,
            db = Dumbbell(c + v(.2, -2.6), lean * .4f, 1.05f),
            farLeg = FarLeg(kn + o, an + o, hip = hip + v(1.4, .4)))
    }

    fun rdl(t: Float): Pose {
        val an = v(0, 5)
        val hip = mix(v(-.5, 52.4), v(-13.5, 48.6), t)
        val lean = lerp(3f, 72f, t)
        val kn = ik(hip, an, T, S, -1)
        val sh = pol(hip, lean, Bones.TORSO)
        val ha = mix(v(3.4, sh.y - 29), v(6.5, sh.y - 29.4f), t)
        val el = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1)
        return Pose(hip, kn, an, sh, lean, lean * .92f, lerp(0f, 44f, t), el, ha, db = Dumbbell(ha, 90f, .95f),
            farLeg = FarLeg(kn + v(3.2, 1.1), v(3.4, 6.2), hip = hip + v(1.4, .4)),
            farArm = FarArm(el + v(2.4, .6), ha + v(3, .8)), farDb = Dumbbell(ha + v(3, .8)))
    }

    fun row(t: Float): Pose {
        val hip = v(-13, 52)
        val lean = 80f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(-19, 5)
        val kn = ik(hip, an, T, S, -1)
        val ha = mix(v(sh.x + 1, sh.y - 30), v(sh.x - 14.5f, sh.y - 9.5f), t)
        val el = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1)
        val fh = v(sh.x + 6, 26.5)
        val fel = ik(sh + v(2, 1), fh, Bones.UPPER_ARM, Bones.FOREARM, 1)
        return Pose(hip, kn, an, sh, lean, 78f, 58f, el, ha, db = Dumbbell(ha),
            farLeg = FarLeg(v(-7, 29.5), v(-29, 28), 170f, hip + v(3, 0)), farArm = FarArm(fel, fh))
    }

    fun step(t: Float): Pose {
        val an = v(11, 35)
        val hip = mix(v(-3, 57), v(8, 80), t)
        val lean = lerp(16f, 4f, t)
        val kn = ik(hip, an, T, S, -1)
        val sh = pol(hip, lean, Bones.TORSO)
        val fan = mix(v(-17, 8.4), v(3, 46), t)
        val fkn = ik(hip + v(1, 0), fan, T, S, -1)
        val ha = v(sh.x + 1.5f, sh.y - 30)
        val el = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, -1)
        return Pose(hip, kn, an, sh, lean, lean * .7f, lerp(6f, 0f, t), el, ha, db = Dumbbell(ha),
            farLeg = FarLeg(fkn, fan, lerp(122f, 96f, t)),
            farArm = FarArm(el + v(4, 1), ha + v(6, 1.2)), farDb = Dumbbell(ha + v(6, 1.2)))
    }

    fun walk(): Pose {
        val hip = v(0, 51.6)
        val lean = 7f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(15, 8)
        val fan = v(-17, 11.5)
        val el = pol(sh, 205f, Bones.UPPER_ARM)
        val fel = pol(sh, 146f, Bones.UPPER_ARM)
        return Pose(hip, ik(hip, an, T, S, -1), an, sh, lean, 5f, 2f, el, pol(el, 112f, Bones.FOREARM), 76f,
            farLeg = FarLeg(ik(hip, fan, T, S, -1), fan, 128f), farArm = FarArm(fel, pol(fel, 58f, Bones.FOREARM)))
    }

    fun rest(): Pose {
        val hip = v(-6, 7.4)
        val lean = -24f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(20, 5)
        val fan = v(40, 6.2)
        val ha = v(-27, 2.6)
        val fha = v(9, 30.5)
        return Pose(hip, ik(hip, an, T, S, -1), an, sh, lean, -14f, -6f,
            ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, -1), ha,
            farLeg = FarLeg(ik(hip, fan, T, S, -1), fan, 18f),
            farArm = FarArm(ik(sh, fha, Bones.UPPER_ARM, Bones.FOREARM, 1), fha))
    }

    fun press(t: Float): Pose {
        val hip = v(0, 52.4)
        val lean = 1f
        val sh = pol(hip, lean, Bones.TORSO)
        val an = v(0, 5)
        val kn = ik(hip, an, T, S, -1)
        val ha = mix(v(sh.x + 5, sh.y + 4), v(sh.x + 1, sh.y + 29.5f), t)
        val el = ik(sh, ha, Bones.UPPER_ARM, Bones.FOREARM, 1)
        return Pose(hip, kn, an, sh, lean, 1f, -4f, el, ha, db = Dumbbell(ha),
            farLeg = FarLeg(kn + v(3, 1), v(3.2, 6), hip = hip + v(1, 0)),
            farArm = FarArm(el + v(3, .4), ha + v(3.4, .6)), farDb = Dumbbell(ha + v(3.4, .6)))
    }

    /** The same nine pictures as design/work/test.js. */
    fun cells(): List<SvgSheet.Cell> {
        val wide = ViewBox(-55f, -112f, 110f, 118f)
        fun c(n: String, p: Pose, bg: String = "#FFB21A", still: List<Prop> = emptyList(), box: ViewBox = wide) =
            SvgSheet.Cell(n, p, still, box, bg)
        return listOf(
            c("squat0", squat(0f)), c("squat1", squat(1f)), c("squat bad", squat(1f, true)),
            c("rdl", rdl(1f)), c("row", row(1f), "#F0573E", Props.bench(-16f, 25f, 40f)),
            c("step", step(.35f), "#1B8A8F", Props.box(0f, 30f, 30f), ViewBox(-55f, -118f, 110f, 122f)),
            c("walk", walk(), "#9ED2FF"), c("rest", rest(), "#CFC6F2"),
            c("press", press(1f), "#F0573E", box = ViewBox(-55f, -128f, 110f, 132f)),
        )
    }

    @JvmStatic
    fun main(args: Array<String>) {
        SvgSheet.write(File(args[0]), cells(), 3, 500, 480)
        val glyphs = listOf(squat(1f), rdl(1f), press(1f), walk(), rest(), step(.35f))
        File(args[1]).writeText(
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${glyphs.size * 160}\" height=\"160\">" +
                glyphs.mapIndexed { i, p ->
                    "<svg x=\"${i * 160}\" width=\"160\" height=\"160\" viewBox=\"-60 -125 120 130\">${SvgSheet.glyph(p)}</svg>"
                }.joinToString("") + "</svg>",
        )
    }
}

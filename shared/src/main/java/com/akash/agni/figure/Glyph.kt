package com.akash.agni.figure

/** The one-color stick figure for tiles and icons: stroke [limbs] and [weights], fill the head circle. */
class Stick(
    val limbs: PathData,
    val weights: PathData,
    val headX: Float,
    val headY: Float,
    val headRadius: Float = 7.5f,
    val limbWidth: Float = 9f,
    val weightWidth: Float = 13f,
)

object Glyph {
    /** Strokes with round caps and joins. Coordinates are y down, like [PathData]. */
    fun draw(pose: Pose): Stick {
        val limbs = PathData()
        fun line(vararg p: Vec) {
            limbs.moveTo(p[0].x, -p[0].y)
            for (i in 1 until p.size) limbs.lineTo(p[i].x, -p[i].y)
        }
        pose.farLeg?.let { line(pose.hip, it.kn, it.an) }
        line(pose.sh, pose.hip, pose.kn, pose.an)
        if (pose.el != null && pose.ha != null) line(pose.sh, pose.el, pose.ha)
        val far = pose.farArm
        if (far != null && pose.db == null) line(pose.sh, far.el, far.ha)
        val weights = PathData()
        pose.db?.let {
            for (end in floatArrayOf(1f, -1f)) {
                val a = pol(it.c, it.deg, 8 * end)
                val b = pol(it.c, it.deg, 3 * end)
                weights.moveTo(a.x, -a.y)
                weights.lineTo(b.x, -b.y)
            }
        }
        val head = pol(pose.sh, pose.neck, 13f)
        return Stick(limbs, weights, head.x, -head.y)
    }
}

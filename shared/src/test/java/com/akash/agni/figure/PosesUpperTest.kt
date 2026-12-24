package com.akash.agni.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PosesUpperTest {
    private val motions = PosesUpper.ids.associateWith { PosesUpper.motion(it)!! }
    private val times = (0..20).map { it / 20f }

    /** Every frame of every move, and every mistake. */
    private fun frames(): List<Pair<String, Pose>> = motions.flatMap { (id, m) ->
        times.map { "$id at $it" to m.pose(it) } + m.mistakes.map { "$id, ${it.label}" to it.pose }
    }

    private fun length(name: String, a: Vec, b: Vec, expected: Float) =
        assertEquals(name, expected, a.dist(b), .15f)

    @Test
    fun coversItsExercises() {
        assertEquals(14, motions.size)
        assertNull(PosesUpper.motion("goblet_squat"))
    }

    @Test
    fun bonesNeverStretch() {
        for ((name, p) in frames()) {
            val farLeg = p.farLeg!!
            val farArm = p.farArm!!
            length("$name thigh", p.hip, p.kn, Bones.THIGH)
            length("$name shin", p.kn, p.an, Bones.SHIN)
            length("$name torso", p.hip, p.sh, Bones.TORSO)
            length("$name upper arm", p.sh2 ?: p.sh, p.el!!, Bones.UPPER_ARM)
            length("$name forearm", p.el!!, p.ha!!, Bones.FOREARM)
            length("$name far thigh", farLeg.hip!!, farLeg.kn, Bones.THIGH)
            length("$name far shin", farLeg.kn, farLeg.an, Bones.SHIN)
            length("$name far upper arm", farArm.sh!!, farArm.el, Bones.UPPER_ARM)
            length("$name far forearm", farArm.el, farArm.ha, Bones.FOREARM)
        }
    }

    @Test
    fun nothingGoesThroughTheFloor() {
        for ((id, m) in motions) {
            val scene = Scene()
            val poses = times.map { m.pose(it) } + m.mistakes.map { it.pose }
            for (p in poses) {
                Figure.draw(p, scene)
                for (s in scene.shapes) s.path.forEachPoint { _, y -> assertTrue("$id ${s.role} $y", y <= 1.5f) }
            }
        }
    }

    @Test
    fun everyFrameFitsItsPicture() {
        for ((id, m) in motions) {
            val box = m.viewBox
            val scene = Scene()
            for (t in times) {
                Figure.draw(m.pose(t), scene, m.props)
                for (s in scene.shapes) s.path.forEachPoint { x, y ->
                    assertTrue("$id ${s.role} x=$x at $t", x >= box.left - 1 && x <= box.left + box.width + 1)
                    assertTrue("$id ${s.role} y=$y at $t", y >= box.top - 1 && y <= box.top + box.height + 1)
                }
            }
        }
    }

    @Test
    fun feetStayPlanted() {
        for ((id, m) in motions) {
            val start = m.pose(0f)
            for (t in times) {
                assertTrue("$id foot moved at $t", start.an.dist(m.pose(t).an) < .2f)
                assertTrue("$id far foot moved at $t", start.farLeg!!.an.dist(m.pose(t).farLeg!!.an) < .2f)
            }
        }
    }

    @Test
    fun handsStayOnWhatTheyRestOn() {
        for (id in listOf("pushup", "knee_pushup", "incline_pushup")) {
            val m = motions.getValue(id)
            val hand = m.pose(0f).ha!!
            for (t in times) assertTrue("$id hand slid at $t", hand.dist(m.pose(t).ha!!) < .01f)
        }
        val row = motions.getValue("db_row")
        val support = row.pose(0f).farArm!!.ha
        for (t in times) assertTrue(support.dist(row.pose(t).farArm!!.ha) < .01f)
    }

    /** A lever cannot change length, so the handle stays on a circle around the machine's pivot. */
    @Test
    fun machineHandlesMoveOnAnArc() {
        for (id in listOf("machine_chest_press", "machine_shoulder_press")) {
            val m = motions.getValue(id)
            val a = m.pose(0f).ha!!
            val b = m.pose(.5f).ha!!
            val c = m.pose(1f).ha!!
            val d = 2 * (a.x * (b.y - c.y) + b.x * (c.y - a.y) + c.x * (a.y - b.y))
            fun sq(p: Vec) = p.x * p.x + p.y * p.y
            val pivot = Vec(
                (sq(a) * (b.y - c.y) + sq(b) * (c.y - a.y) + sq(c) * (a.y - b.y)) / d,
                (sq(a) * (c.x - b.x) + sq(b) * (a.x - c.x) + sq(c) * (b.x - a.x)) / d,
            )
            val radius = pivot.dist(a)
            for (t in times) assertEquals("$id at $t", radius, pivot.dist(m.pose(t).ha!!), .3f)
        }
    }

    @Test
    fun aGoodRepKeepsTheNeckNeutralAndTheBackStraight() {
        for ((id, m) in motions) for (t in times) {
            val p = m.pose(t)
            assertTrue("$id neck at $t", abs(p.neck - p.lean) <= 16f)
            assertEquals("$id back at $t", 0f, p.round, 0f)
        }
    }

    @Test
    fun aPushUpIsOneStraightLine() {
        for (id in listOf("pushup", "incline_pushup", "knee_pushup")) for (t in times) {
            val p = motions.getValue(id).pose(t)
            // the knee lies on the line from hip to foot, and the torso continues the thigh
            val thigh = kotlin.math.atan2(p.hip.x - p.kn.x, p.hip.y - p.kn.y) / DEG
            assertEquals("$id at $t", thigh, p.lean, .5f)
        }
    }
}

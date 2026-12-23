package com.akash.agni.figure

import com.akash.agni.data.Exercises
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FigureTest {
    private val times = (0..40).map { it / 40f }
    private val motions = ExercisePoses.ids.associateWith { requireNotNull(ExercisePoses.motion(it)) { it } }

    private fun bone(what: String, a: Vec, b: Vec, length: Float) =
        assertEquals(what, length, a.dist(b), length * .01f)

    private fun checkBones(name: String, p: Pose) {
        bone("$name thigh", p.hip, p.kn, Bones.THIGH)
        bone("$name shin", p.kn, p.an, Bones.SHIN)
        bone("$name torso", p.hip, p.sh, Bones.TORSO)
        p.farLeg?.let {
            bone("$name far thigh", it.hip ?: (p.hip + Vec(1f, 0f)), it.kn, Bones.THIGH)
            bone("$name far shin", it.kn, it.an, Bones.SHIN)
        }
        val el = p.el
        val ha = p.ha
        if (el != null && ha != null) {
            bone("$name upper arm", p.sh2 ?: p.sh, el, Bones.UPPER_ARM)
            bone("$name forearm", el, ha, Bones.FOREARM)
        }
        p.farArm?.let {
            bone("$name far upper arm", it.sh ?: (p.sh + Vec(1f, 0f)), it.el, Bones.UPPER_ARM)
            bone("$name far forearm", it.el, it.ha, Bones.FOREARM)
        }
    }

    @Test
    fun bonesKeepTheirLengthThroughEveryMove() {
        for ((id, m) in motions) for (t in times) checkBones("$id at $t", m.pose(t))
    }

    @Test
    fun nothingGoesThroughTheFloor() {
        val scene = Scene()
        for ((id, m) in motions) {
            for (p in times.map(m.pose) + m.mistakes.map { it.pose }) {
                Figure.draw(p, scene, m.props)
                for (s in scene.shapes) s.path.forEachPoint { x, y ->
                    assertTrue("$id ${s.role} at $x,$y", x.isFinite() && y.isFinite() && y <= 1.3f)
                }
            }
        }
    }

    @Test
    fun theWholeMoveFitsInItsViewBox() {
        val scene = Scene()
        for ((id, m) in motions) {
            val b = m.viewBox
            for (p in times.map(m.pose) + m.mistakes.map { it.pose }) {
                Figure.draw(p, scene, m.props)
                for (s in scene.shapes) s.path.forEachPoint { x, y ->
                    assertTrue(
                        "$id ${s.role} at $x,$y",
                        x >= b.left - 1 && x <= b.left + b.width + 1 && y >= b.top - 1 && y <= b.top + b.height + 1,
                    )
                }
            }
        }
    }

    private fun stays(id: String, what: String, part: (Pose) -> Vec) {
        val m = motions.getValue(id)
        val start = part(m.pose(0f))
        for (t in times) assertTrue("$id $what moved at $t", start.dist(part(m.pose(t))) < .05f)
    }

    private fun toe(an: Vec, foot: Float) = an - (ankleOverToe(Vec(0f, 0f), foot))

    @Test
    fun feetStayPlanted() {
        for (id in listOf("goblet_squat", "db_rdl", "split_squat", "trx_split_squat", "cable_pull_through", "step_up", "glute_bridge", "plank", "bird_dog")) {
            stays(id, "near ankle") { it.an }
        }
        for (id in listOf("split_squat", "trx_split_squat", "walking_lunge")) {
            stays(id, "back toe") { p -> toe(p.farLeg!!.an, p.farLeg!!.foot) }
        }
        stays("free_activity", "front ankle") { it.an }
    }

    @Test
    fun handsStayOnTheirHandles() {
        for (id in listOf("leg_curl", "leg_press", "bike_warmup", "bike_intervals", "stair_climber")) stays(id, "hand") { it.ha!! }
        stays("plank", "elbow") { it.el!! }
        stays("side_plank", "lower elbow") { it.farArm!!.el }
    }

    @Test
    fun squatKeepsKneesOverToesAndHeelsDown() {
        val m = motions.getValue("goblet_squat")
        for (t in times) {
            val p = m.pose(t)
            assertTrue("knee past the toe at $t", p.kn.x <= p.an.x + 11f)
            assertEquals("heel up at $t", Bones.ANKLE, p.an.y, .01f)
        }
    }

    @Test
    fun deadliftKeepsShinsUprightBackFlatAndWeightClose() {
        val m = motions.getValue("db_rdl")
        for (t in times) {
            val p = m.pose(t)
            assertTrue("shin at $t", abs(angle(p.an, p.kn)) < 16f)
            assertTrue("dumbbell away from the legs at $t", p.ha!!.x - p.an.x < 7f)
            assertEquals(0f, p.round, 0f)
        }
    }

    @Test
    fun splitSquatDropsTheBackKneeStraightDown() {
        for (id in listOf("split_squat", "trx_split_squat", "walking_lunge")) {
            val p = motions.getValue(id).pose(1f)
            val back = p.farLeg!!
            assertTrue("$id knee under hip", abs(back.kn.x - back.hip!!.x) < 3f)
            assertTrue("$id knee near the floor", back.kn.y in 4f..10f)
            assertTrue("$id front shin upright", abs(angle(p.an, p.kn)) < 10f)
        }
    }

    @Test
    fun loopingMovesEndWhereTheyStart() {
        for ((id, m) in motions) {
            if (!m.loops) continue
            val a = m.pose(0f)
            val b = m.pose(1f)
            assertTrue(id, a.an.dist(b.an) < .05f && a.hip.dist(b.hip) < .05f && a.ha!!.dist(b.ha!!) < .05f)
        }
    }

    @Test
    fun everyLowerBodyCoreAndCardioExerciseHasAMotion() {
        val upper = setOf(
            "lat_pulldown", "band_pulldown", "chest_supported_row", "db_row", "trx_row", "cable_row", "db_bench",
            "machine_chest_press", "incline_pushup", "knee_pushup", "pushup", "db_shoulder_press",
            "machine_shoulder_press", "pallof_press",
        )
        for (e in Exercises.all) if (e.id !in upper) assertNotNull(e.id, ExercisePoses.motion(e.id))
    }

    @Test
    fun requiredMistakesAreShown() {
        fun labels(id: String) = motions.getValue(id).mistakes.map { it.label }
        assertTrue(labels("goblet_squat").containsAll(listOf("Chest drops forward", "Heels lift")))
        assertTrue(labels("db_rdl").containsAll(listOf("Back rounds", "Knees bend too much")))
        assertTrue("Hips sag" in labels("plank"))
    }

    @Test
    fun aReusedSceneDrawsTheSameFrame() {
        val m = motions.getValue("goblet_squat")
        val scene = Scene()
        Figure.draw(m.pose(1f), scene)
        Figure.draw(m.pose(0f), scene)
        val fresh = Figure.draw(m.pose(0f))
        assertEquals(fresh.map { it.role to SvgSheet.d(it.path) }, scene.shapes.map { it.role to SvgSheet.d(it.path) })
    }

    @Test
    fun circlesMadeFromCubicsStayRound() {
        val path = PathData().apply { circle(3f, -4f, 10f) }
        var last = Vec(0f, 0f)
        path.replay(object : PathSink {
            override fun moveTo(x: Float, y: Float) { last = Vec(x, y) }
            override fun lineTo(x: Float, y: Float) {}
            override fun quadTo(cx: Float, cy: Float, x: Float, y: Float) {}
            override fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) {
                val mid = Vec((last.x + 3 * c1x + 3 * c2x + x) / 8, (last.y + 3 * c1y + 3 * c2y + y) / 8)
                assertEquals(10f, mid.dist(Vec(3f, -4f)), .03f)
                last = Vec(x, y)
            }
            override fun close() {}
        })
    }

    @Test
    fun glyphHasLimbsAndAHeadAboveTheShoulders() {
        val pose = motions.getValue("db_rdl").pose(0f)
        val g = Glyph.draw(pose)
        assertTrue(!g.limbs.isEmpty && !g.weights.isEmpty)
        assertTrue(g.headY < -pose.sh.y)
    }
}

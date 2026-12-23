package com.akash.agni.form

import com.akash.agni.figure.ExercisePoses
import com.akash.agni.figure.Motion
import com.akash.agni.figure.Pose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FormAnalyzerTest {

    private fun motion(m: Move): Motion = ExercisePoses.motion(m.id)!!

    private fun good(m: Move, reps: Int): SetSpec {
        val pose = motion(m).pose
        return when (m) {
            Move.GOBLET_SQUAT -> SetSpec(pose, reps, 3000, 1000)
            Move.RDL -> SetSpec(pose, reps, 3000, 1000)
            Move.SPLIT_SQUAT -> SetSpec(pose, reps, 2000, 1000, holdMs = 1000)
            Move.PUSH_UP -> SetSpec(pose, reps, 2000, 1000)
            Move.SHOULDER_PRESS -> SetSpec(pose, reps, 1000, 3000)
            // Into the plank once, then still.
            Move.PLANK -> SetSpec({ t -> pose(t) }, 1, 1500, 1500, holdMs = 20_000)
        }
    }

    /** A set whose reps end in the figure's drawn mistake. */
    private fun faulty(m: Move, label: String, reps: Int): SetSpec {
        val mistake = motion(m).mistakes.first { it.label == label }.pose
        val g = good(m, reps)
        val start = motion(m).pose(0f)
        return SetSpec({ t -> between(start, mistake, t) }, g.reps, g.downMs, g.upMs, g.holdMs, g.restMs)
    }

    private val legs = setOf(Joints.KNEE, Joints.ANKLE, Joints.HEEL, Joints.TOE)

    private fun run(m: Move, set: SetSpec, seed: Int, occlude: Set<Int> = setOf(Joints.KNEE, Joints.ANKLE), mirrored: Boolean = seed % 4 >= 2) =
        FormAnalyzer.analyze(m, record(Camera(seed, fps = if (seed % 2 == 0) 30 else 12, mirrored = mirrored), set, occlude = if (m.hold || m == Move.PUSH_UP) setOf(Joints.ELBOW) else occlude))

    private fun describe(a: Analysis) =
        "${a.cantTell} count=${a.count} fixes=${a.fixes} " + a.reps.joinToString { "k=${a.run { it.knee.toInt() }} l=${it.lean.toInt()} b=${it.bodyBend.toInt()} h=${it.heelRise.toInt()} z=${it.height}" }

    private fun correct(m: Move) {
        val problems = ArrayList<String>()
        for (seed in 0 until 200) {
            val reps = 3 + seed % 8
            val a = run(m, good(m, reps), seed)
            val ok = a.cantTell == null && a.fixes.isEmpty() && a.good != null &&
                if (m.hold) a.holdSeconds in 20..26 else a.reps.size == reps
            if (!ok) problems.add("seed $seed reps $reps: ${describe(a)}")
        }
        assertTrue("${problems.size} of 200 wrong:\n" + problems.take(8).joinToString("\n"), problems.isEmpty())
    }

    @Test fun correctSquats() = correct(Move.GOBLET_SQUAT)
    @Test fun correctDeadlifts() = correct(Move.RDL)
    @Test fun correctSplitSquats() = correct(Move.SPLIT_SQUAT)
    @Test fun correctPushUps() = correct(Move.PUSH_UP)
    @Test fun correctPresses() = correct(Move.SHOULDER_PRESS)
    @Test fun correctPlanks() = correct(Move.PLANK)

    /** [atLeast] of 100 recordings must report [check]; none may report anything else. */
    private fun flagged(m: Move, set: SetSpec, check: Check, atLeast: Int = 100) {
        val problems = ArrayList<String>()
        for (seed in 0 until 100) {
            val a = run(m, set, seed)
            val found = a.fixes.map { it.check }
            val counted = a.cantTell == null && (m.hold || a.reps.size == set.reps)
            assertTrue("seed $seed: ${describe(a)}", counted && (found == listOf(check) || found.isEmpty()))
            if (found.isEmpty()) problems.add("seed $seed: ${describe(a)}")
        }
        assertTrue(
            "$check missed in ${problems.size} of 100:\n" + problems.take(8).joinToString("\n"),
            100 - problems.size >= atLeast,
        )
    }

    @Test fun squatChestDrop() = flagged(Move.GOBLET_SQUAT, faulty(Move.GOBLET_SQUAT, "Chest drops forward", 5), Check.SQUAT_CHEST)
    /** The drawn heel lift (22 degrees) is close to the method's error, so a few recordings may miss it. */
    @Test fun squatHeelsLift() =
        flagged(Move.GOBLET_SQUAT, faulty(Move.GOBLET_SQUAT, "Heels lift", 5), Check.SQUAT_HEELS, atLeast = 95)
    @Test fun squatShallow() = flagged(Move.GOBLET_SQUAT, good(Move.GOBLET_SQUAT, 5).shallow(.27f), Check.SQUAT_DEPTH)
    @Test fun deadliftSquatted() = flagged(Move.RDL, faulty(Move.RDL, "Knees bend too much", 5), Check.RDL_KNEES)
    @Test fun splitChestForward() = flagged(Move.SPLIT_SQUAT, faulty(Move.SPLIT_SQUAT, "Chest tips forward", 5), Check.SPLIT_CHEST)
    @Test fun splitShallow() = flagged(Move.SPLIT_SQUAT, good(Move.SPLIT_SQUAT, 5).shallow(.3f), Check.SPLIT_DEPTH)
    /**
     * The drawn arch leans 18 degrees back, only 3 past the limit, so it is found in most recordings but not
     * all. A clear arch is always found.
     */
    @Test fun pressArched() {
        flagged(Move.SHOULDER_PRESS, faulty(Move.SHOULDER_PRESS, "Back arches", 5), Check.PRESS_BACK, atLeast = 80)
        val start = motion(Move.SHOULDER_PRESS).pose(0f)
        val arch = motion(Move.SHOULDER_PRESS).mistakes.single().pose
        val g = good(Move.SHOULDER_PRESS, 5)
        flagged(Move.SHOULDER_PRESS, SetSpec({ t -> between(start, arch, t * 1.35f) }, 5, g.downMs, g.upMs), Check.PRESS_BACK)
    }
    @Test fun pressShort() = flagged(Move.SHOULDER_PRESS, good(Move.SHOULDER_PRESS, 5).shallow(.4f), Check.PRESS_HEIGHT)
    @Test fun pushUpShallow() = flagged(Move.PUSH_UP, good(Move.PUSH_UP, 5).shallow(.36f), Check.PUSH_DEPTH)
    @Test fun plankSags() = flagged(Move.PLANK, faulty(Move.PLANK, "Hips sag", 1), Check.PLANK_SAG)
    @Test fun plankPiked() = flagged(Move.PLANK, faulty(Move.PLANK, "Hips too high", 1), Check.PLANK_PIKE)

    /** The figure draws the sag at one point of the rep; here the hips hang through every rep. */
    @Test fun pushUpSags() {
        val pose = motion(Move.PUSH_UP).pose
        val sag = motion(Move.PUSH_UP).mistakes.first { it.label == "Hips sag" }.pose
        val offset = com.akash.agni.figure.Vec(sag.hip.x - pose(.4f).hip.x, sag.hip.y - pose(.4f).hip.y)
        val g = good(Move.PUSH_UP, 5)
        flagged(Move.PUSH_UP, SetSpec({ t -> pose(t).let { it.copy(hip = it.hip + offset) } }, 5, g.downMs, g.upMs), Check.PUSH_SAG)
    }

    /** A fault in one rep of six is a slip, not a fault. */
    @Test fun oneBadRepIsNotReported() {
        val pose = motion(Move.GOBLET_SQUAT).pose
        val bad = motion(Move.GOBLET_SQUAT).mistakes.first { it.label == "Chest drops forward" }.pose
        for (seed in 0 until 50) {
            var down = false
            var rep = 0
            val set = SetSpec({ t ->
                if (t > .5f && !down) { down = true; rep++ }
                if (t < .2f) down = false
                if (rep == 3) between(pose(0f), bad, t) else pose(t)
            }, 6, 3000, 1000)
            val a = run(Move.GOBLET_SQUAT, set, seed)
            assertEquals("seed $seed ${describe(a)}", 6, a.reps.size)
            assertTrue("seed $seed ${describe(a)}", a.fixes.isEmpty())
        }
    }

    @Test fun hiddenLegsCannotBeJudged() {
        for (m in Move.entries.filter { it != Move.SHOULDER_PRESS }) for (seed in 0 until 20) {
            val a = FormAnalyzer.analyze(m, record(Camera(seed), good(m, 4), hidden = legs))
            assertEquals("$m seed $seed ${describe(a)}", CantTell.HIDDEN, a.cantTell)
            assertTrue(a.fixes.isEmpty())
        }
    }

    @Test fun hiddenArmsCannotBeJudged() {
        for (m in listOf(Move.PUSH_UP, Move.SHOULDER_PRESS)) {
            val a = FormAnalyzer.analyze(m, record(Camera(1), good(m, 4), hidden = setOf(Joints.ELBOW, Joints.WRIST)))
            assertEquals("$m", CantTell.HIDDEN, a.cantTell)
        }
    }

    @Test fun cutOffFeetCannotBeJudged() {
        val cam = Camera(3)
        val pose = motion(Move.GOBLET_SQUAT).pose
        // The phone points too high: the ankles are below the picture.
        val frames = (0..150).map { cam.frame(pose(0f), it * 50L, shift = com.akash.agni.figure.Vec(0f, -30f)) }
        assertEquals(CantTell.CUT_OFF, FormAnalyzer.analyze(Move.GOBLET_SQUAT, frames).cantTell)
    }

    @Test fun facingTheCameraCannotBeJudged() {
        val frames = record(Camera(4), good(Move.GOBLET_SQUAT, 4)).map { f ->
            val points = f.points.toMutableList()
            // Shoulders 0.7 torso lengths apart, as seen from the front.
            val torso = 29f / 150f
            points[Joints.SHOULDER + 1] = points[Joints.SHOULDER].let { it.copy(x = it.x + torso * .7f) }
            BodyFrame(f.timeMs, points, f.width)
        }
        assertEquals(CantTell.NOT_SIDE_ON, FormAnalyzer.analyze(Move.GOBLET_SQUAT, frames).cantTell)
    }

    @Test fun nobodyAndStandingStill() {
        val empty = (0..100).map { BodyFrame(it * 50L, emptyList(), .75f) }
        assertEquals(CantTell.NOBODY, FormAnalyzer.analyze(Move.RDL, empty).cantTell)
        val cam = Camera(5)
        for (m in Move.entries.filter { !it.hold }) {
            val pose = motion(m).pose(0f)
            val still = (0..200).map { cam.frame(pose, it * 50L) }
            assertEquals("$m", CantTell.NO_REPS, FormAnalyzer.analyze(m, still).cantTell)
        }
    }

    /** After the set he walks to the phone: bending knees while moving along is not a squat. */
    @Test fun walkingIsNotCounted() {
        val walk = ExercisePoses.motion("incline_walk")!!.pose
        for (seed in 0 until 20) for (m in listOf(Move.GOBLET_SQUAT, Move.SPLIT_SQUAT, Move.RDL)) {
            val cam = Camera(seed)
            val set = record(cam, good(m, 4))
            val end = set.last().timeMs
            val walking = (1..60).map {
                cam.frame(walk((it / 24f) % 1f), end + it * 50L, shift = com.akash.agni.figure.Vec(it * .8f, 0f))
            }
            assertEquals("$m seed $seed", 4, FormAnalyzer.analyze(m, set + walking).reps.size)
        }
    }

    @Test fun measuresTheBottomOfEachRep() {
        val a = run(Move.GOBLET_SQUAT, good(Move.GOBLET_SQUAT, 3), 7)
        assertNull(a.cantTell)
        for (r in a.reps) {
            assertEquals(29f, r.lean, 8f)
            assertTrue("knee ${r.knee}", r.knee in 55f..100f)
        }
    }

    /** The cues are the guide's own words wherever the guide has one. */
    @Test fun cuesComeFromTheGuide() {
        val guide = File("../app/src/main/assets/guide.json").readText()
        val own = setOf(Check.SQUAT_DEPTH, Check.PUSH_PIKE, Check.PRESS_HEIGHT, Check.SPLIT_DEPTH, Check.PUSH_DEPTH)
        for (c in Check.entries - own) assertTrue("$c: ${c.cue}", guide.contains("\"${c.cue}\""))
    }

    private fun SetSpec.shallow(to: Float) = SetSpec({ t -> pose(t * to) }, reps, downMs, upMs, holdMs, restMs)
}

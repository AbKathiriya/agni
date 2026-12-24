package com.akash.agni.form

import com.akash.agni.figure.ExercisePoses
import com.akash.agni.figure.Vec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CheckSessionTest {
    private val squat = ExercisePoses.motion("goblet_squat")!!.pose
    private val stand = squat(0f)

    /** Feeds [ms] of frames from [at] and returns the time after them. */
    private fun CheckSession.feed(cam: Camera, at: Long, ms: Long, t: (Long) -> Float = { 0f }): Long {
        var now = at
        while (now < at + ms) {
            on(cam.frame(squat(t(now - at)), now))
            now += 50
        }
        return now
    }

    /** [reps] squats of 3 s down, 1 s up, then standing. */
    private fun reps(reps: Int): (Long) -> Float = { ms ->
        val x = ms % 4600
        if (ms >= reps * 4600L) 0f else if (x < 3000) x / 3000f else if (x < 4000) 1f - (x - 3000) / 1000f else 0f
    }

    @Test fun countsDownThenStopsFourSecondsAfterTheLastRep() {
        val s = CheckSession(Move.GOBLET_SQUAT)
        val cam = Camera(1)
        var now = s.feed(cam, 0, 1000)
        assertEquals(Stage.FRAMING, s.live.stage)
        now = s.feed(cam, now, 1000)
        assertEquals(Stage.COUNTDOWN, s.live.stage)
        assertEquals(5, s.live.countdown)
        now = s.feed(cam, now, 5000)
        assertEquals(Stage.RECORDING, s.live.stage)
        // Three reps take 13.8 s; the last one ends at about 13 s, so 3 s later it still records.
        now = s.feed(cam, now, 3 * 4600 + 2000, reps(3))
        assertEquals(Stage.RECORDING, s.live.stage)
        assertEquals(3, s.live.count)
        s.feed(cam, now, 4000)
        assertEquals(Stage.DONE, s.live.stage)
        assertEquals(3, s.live.result!!.reps.size)
        assertNull(s.live.result!!.cantTell)
    }

    @Test fun waitsWhileYouAreCutOffAndCanBeStartedAnyway() {
        val s = CheckSession(Move.GOBLET_SQUAT)
        val cam = Camera(2)
        for (i in 0 until 100) s.on(cam.frame(stand, i * 50L, shift = Vec(0f, -30f)))
        assertEquals(Stage.FRAMING, s.live.stage)
        assertEquals(Hint.STEP_BACK, s.live.hint)
        s.startCountdown()
        s.on(cam.frame(stand, 5000, shift = Vec(0f, -30f)))
        assertEquals(Stage.COUNTDOWN, s.live.stage)
    }

    @Test fun stopBeforeAnyRepGivesNoJudgement() {
        val s = CheckSession(Move.GOBLET_SQUAT)
        assertEquals(CantTell.NOBODY, s.stop().result!!.cantTell)
    }

    @Test fun framingHints() {
        val cam = Camera(3)
        fun hint(frames: List<BodyFrame>) = framingHint(Move.GOBLET_SQUAT, frames)
        assertEquals(Hint.OK, hint((0..10).map { cam.frame(stand, it * 50L) }))
        assertEquals(Hint.NOBODY, hint((0..10).map { BodyFrame(it * 50L, emptyList(), .75f) }))
        assertEquals(Hint.HIDDEN, hint((0..10).map { cam.frame(stand, it * 50L, hidden = setOf(Joints.ANKLE)) }))
        val front = (0..10).map { i ->
            val f = cam.frame(stand, i * 50L)
            val p = f.points.toMutableList()
            p[Joints.SHOULDER + 1] = p[Joints.SHOULDER].let { it.copy(x = it.x + 29f / 150f * .7f) }
            BodyFrame(f.timeMs, p, f.width)
        }
        assertEquals(Hint.TURN, hint(front))
    }

    @Test fun logCountsSetsCloseCountsAndFalseAlarms() {
        val file = File.createTempFile("checks", ".jsonl").apply { delete() }
        val log = CheckLog(file)
        assertTrue(log.summary().isEmpty())
        log.add(CheckRecord("2026-12-23", Move.GOBLET_SQUAT, 10, 9, emptyList(), true))
        log.add(CheckRecord("2026-12-23", Move.GOBLET_SQUAT, 7, 10, listOf("SQUAT_CHEST"), false))
        log.add(CheckRecord("2026-12-24", Move.GOBLET_SQUAT, 8, 8, listOf("SQUAT_DEPTH"), true))
        log.add(CheckRecord("2026-12-24", Move.PLANK, 30, 33, emptyList(), false))
        file.appendText("half a li")
        val squats = log.summary().first { it.move == Move.GOBLET_SQUAT }
        assertEquals(MoveSummary(Move.GOBLET_SQUAT, 3, 2, 1), squats)
        assertEquals(MoveSummary(Move.PLANK, 1, 1, 0), log.summary().first { it.move == Move.PLANK })
        file.delete()
    }

    @Test fun overlayFollowsFitMirrorAndTurn() {
        // A 3:4 picture in a view twice as wide as it needs: centred, 600 px high.
        assertEquals(P(150f, 0f), toView(0f, 0f, .75f, 0, false, 750f, 600f).round())
        assertEquals(P(600f, 0f), toView(0f, 0f, .75f, 0, true, 750f, 600f).round())
        // Turned a quarter clockwise, the top left corner goes to the top right.
        assertEquals(P(800f, 0f), toView(0f, 0f, .75f, 90, false, 800f, 600f).round())
        assertEquals(P(0f, 600f), toView(0f, 0f, .75f, 270, false, 800f, 600f).round())
        assertEquals(P(450f, 600f), toView(0f, 0f, .75f, 180, false, 450f, 600f).round())
        assertEquals(3, rotationFor(90))
        assertEquals(1, rotationFor(270))
        assertEquals(0, rotationFor(350))
    }

    private fun P.round() = P(Math.round(x).toFloat(), Math.round(y).toFloat())
}

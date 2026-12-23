package com.akash.agni.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the coach says when, on a clock that the test moves. */
class VoiceScheduleTest {
    private val schedule = VoiceSchedule()
    private var now = 1_000L

    private val rep = VoiceMoment(
        "a:1", "goblet_squat", "Goblet squat", set = 1, sets = 3, resting = false, paused = false,
        secondsLeft = 0, totalSeconds = 0, cues = listOf("Chest up", "Knees out"),
    )

    /** Feeds [m] every 250 ms for [seconds]; [left] gives the timer at each step. */
    private fun run(m: VoiceMoment, seconds: Double, left: ((Double) -> Int)? = null): List<String> {
        val said = mutableListOf<String>()
        var t = 0.0
        while (t <= seconds) {
            said += schedule.next(if (left == null) m else m.copy(secondsLeft = left(t)), now)
            now += 250
            t += .25
        }
        return said
    }

    @Test
    fun namesTheSetThenOneCueSixSecondsIn() {
        assertEquals(listOf("Goblet squat, set 1 of 3"), run(rep, 5.0))
        assertEquals(listOf("Chest up"), run(rep, 2.0))
        assertTrue(run(rep, 30.0).isEmpty())
    }

    @Test
    fun theCueRotatesFromSetToSet() {
        run(rep, 8.0)
        val second = run(rep.copy(setKey = "a:2", set = 2), 8.0)
        assertEquals(listOf("Goblet squat, set 2 of 3", "Knees out"), second)
        assertEquals("Chest up", run(rep.copy(setKey = "a:3", set = 3), 8.0).last())
    }

    @Test
    fun aWarmupSetSaysSo() {
        assertEquals("Goblet squat, warm-up set", run(rep.copy(set = 0), 1.0).single())
    }

    @Test
    fun timeSpentPausedDoesNotBringTheCueForward() {
        run(rep, 3.0)
        assertTrue(run(rep.copy(paused = true), 20.0).isEmpty())
        assertTrue(run(rep, 2.0).isEmpty())
        assertEquals(listOf("Chest up"), run(rep, 2.0))
    }

    @Test
    fun aTimedSetGetsItsCueAtHalfAndSwitchesSidesOnce() {
        val hold = rep.copy(name = "Side plank", sets = 2, totalSeconds = 50, sideSeconds = 25, cues = listOf("Hips up"))
        val said = run(hold, 49.0) { 50 - it.toInt() }
        assertEquals(listOf("Side plank, set 1 of 2", "Switch sides", "Hips up").toSet(), said.toSet())
        assertEquals(3, said.size)
    }

    @Test
    fun intervalsSayHardAndEasyAtEachChangeAndNoCue() {
        val bike = rep.copy(name = "Bike intervals", sets = 1, totalSeconds = 600, secondsLeft = 600, hard = true)
        assertEquals(listOf("Bike intervals", "Hard"), run(bike, 29.0))
        assertEquals(listOf("Easy"), run(bike.copy(hard = false), 59.0))
        assertEquals(listOf("Hard"), run(bike, 5.0))
    }

    @Test
    fun aRestCountsTenSecondsAndSaysGo() {
        val rest = rep.copy(setKey = "a:2", set = 2, resting = true, totalSeconds = 75, secondsLeft = 75)
        assertEquals(listOf("10 seconds left"), run(rest, 74.0) { 75 - it.toInt() })
        assertEquals("Go. Goblet squat, set 2 of 3", run(rep.copy(setKey = "a:2", set = 2), 1.0).single())
    }

    @Test
    fun whatHappenedWhileTheScreenWasAwayIsNotAnnounced() {
        val rest = rep.copy(resting = true, totalSeconds = 75, secondsLeft = 60)
        run(rest, 1.0)
        now += 90_000
        assertEquals(listOf("Goblet squat, set 1 of 3"), schedule.next(rep, now))
    }
}

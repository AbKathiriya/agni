package com.akash.agni.wear

import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.wear.ui.RotarySteps
import com.akash.agni.wear.ui.TapGuard
import com.akash.agni.wear.workout.Owner
import com.akash.agni.wear.workout.ownerWithin
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import com.akash.agni.wear.ui.ambientFace
import com.akash.agni.wear.ui.clock
import com.akash.agni.wear.ui.todayOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchFacesTest {

    private val t0 = 1_700_000_000_000L
    private val at = { millis: Long -> "@${(millis - t0) / 1000}" }

    private fun start(): Session =
        SessionEngine.start(Plan.upperConditioning, "upper_cond", t0) { SetStart(weightKg = WeightUnit.LB.toKg(40.0)) }

    /** After the warm-up bike and the light set: in the first real set of the pulldown. */
    private fun firstSet(): Session {
        var s = SessionEngine.completeSet(start(), t0 + 300_000)
        s = SessionEngine.completeSet(s, t0 + 330_000)
        return SessionEngine.skipRest(s, t0 + 340_000)
    }

    private fun face(s: Session, now: Long) = ambientFace(s, WeightUnit.LB, now, at)

    @Test
    fun aRunningTimerIsShownAsTheTimeItEnds() {
        val warmup = face(start(), t0 + 10_000)
        assertEquals("Easy bike warm-up", warmup.label)
        assertEquals("@300", warmup.big)
        // Nothing on it depends on the second, so it can't stand still and be wrong.
        assertEquals(warmup, face(start(), t0 + 250_000))
    }

    @Test
    fun aShortRestSaysWhenItEndsAndWhatIsNext() {
        val resting = SessionEngine.completeSet(firstSet(), t0 + 400_000)
        val face = face(resting, t0 + 401_000)
        assertEquals("Rest ends", face.label)
        assertEquals("@475", face.big)
        assertEquals(listOf("Next: Lat pulldown", "Set 2 of 3"), face.lines)
        assertEquals(face, face(resting, t0 + 470_000))
    }

    @Test
    fun aRepSetShowsTheExerciseSetWeightAndElapsedMinutes() {
        val face = face(firstSet(), t0 + 600_000)
        assertEquals("Lat pulldown", face.label)
        assertEquals("15", face.big)
        assertEquals(listOf("15 reps · 40 lb", "Set 1 of 3", "10 min in"), face.lines)
    }

    @Test
    fun aPausedTimerShowsTheTimeThatIsLeft() {
        val paused = SessionEngine.togglePause(start(), t0 + 60_000)
        val face = face(paused, t0 + 500_000)
        assertEquals("4:00", face.big)
        assertEquals("Paused", face.lines.first())
    }

    @Test
    fun intervalsNameTheRhythmNotThePartThatWouldGoStale() {
        var s = start()
        while (s.blockIndex < s.blocks.lastIndex) s = SessionEngine.skipExercise(s, t0 + 1_000)
        val face = face(s, t0 + 2_000)
        assertEquals("Bike intervals", face.label)
        assertEquals("@601", face.big)
        assertTrue("30 s hard, 60 s easy" in face.lines)
    }

    @Test
    fun theEndOfAWorkoutSaysHowManySets() {
        val done = SessionEngine.finish(SessionEngine.completeSet(firstSet(), t0 + 400_000), t0 + 500_000)
        assertEquals("Workout done", face(done, t0 + 500_000).label)
        // The bike, the light set and one real set, as the summary counts them.
        assertEquals("3", face(done, t0 + 500_000).big)
    }

    @Test
    fun aChangedWorkoutGetsItsOwnTime() {
        val planned = Plan.upperConditioning
        assertEquals(45, todayOf(planned, planned).minutes)
        val short = planned.copy(blocks = planned.blocks.take(3))
        val today = todayOf(planned, short)
        assertTrue(today.minutes in 5..30)
        assertEquals("Upper body", today.name)
        assertEquals(DayKind.UPPER, today.kind)
        assertEquals("Incline walk", todayOf(Plan.inclineWalk, Plan.inclineWalk).name)
    }

    @Test
    fun oneClickOfTheBezelIsOneStepAndSmallMovesAddUp() {
        val steps = RotarySteps(50f)
        assertEquals(1, steps.add(136f, 0))
        assertEquals(-1, steps.add(-136f, 10))
        assertEquals(0, steps.add(20f, 20))
        assertEquals(0, steps.add(20f, 30))
        assertEquals(1, steps.add(20f, 40))
        // Turning back starts over, so a wobble does not step.
        assertEquals(0, steps.add(30f, 50))
        assertEquals(0, steps.add(-30f, 60))
        assertEquals(0, steps.add(-10f, 70))
    }

    @Test
    fun partOfAStepIsForgottenAfterAPause() {
        val steps = RotarySteps(50f)
        assertEquals(0, steps.add(40f, 1_000))
        assertEquals(0, steps.add(40f, 1_600))
        assertEquals(1, steps.add(40f, 1_700))
    }

    @Test
    fun aDoubleTapDoesNotReachTheNextScreen() {
        val guard = TapGuard(500)
        guard.shows("set 1", 1_000)
        assertTrue(guard.open(1_000))
        guard.shows("rest", 2_000)
        assertFalse(guard.open(2_200))
        // Redrawing the same screen does not start the wait again.
        guard.shows("rest", 2_400)
        assertTrue(guard.open(2_500))
    }

    @Test
    fun aDiscardedWorkoutSaysSoOnTheDimmedScreen() {
        val face = ambientFace(firstSet(), WeightUnit.LB, t0 + 400_000, at, discarded = true, ended = true)
        assertEquals("Nothing saved", face.label)
    }

    @Test
    fun aSilentHealthServicesIsNotWaitedForEver() = runBlocking {
        assertNull(ownerWithin(20) { awaitCancellation() })
        assertEquals(Owner.OTHER, ownerWithin(20) { Owner.OTHER })
    }

    @Test
    fun longTimesKeepTheirMinutes() {
        assertEquals("0:05", clock(5))
        assertEquals("100:00", clock(6000))
    }
}

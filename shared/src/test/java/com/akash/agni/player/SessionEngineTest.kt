package com.akash.agni.player

import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val E = SessionEngine

class SessionEngineTest {

    @Test fun warmupSetIsSetZeroLightWithThirtySecondsRestAndDoesNotCount() {
        var s = begin(squat)
        assertEquals(0, s.set)
        assertEquals(10.0, s.weightKg, 0.0)
        assertEquals(15, s.reps)
        s = E.completeSet(s, T0 + sec(20))
        assertEquals(Phase.REST, s.phase)
        assertEquals(30, E.secondsLeft(s, T0 + sec(20)))
        assertEquals(20.0, s.weightKg, 0.0) // the rest screen already shows the coming set
        assertEquals(0, s.sets.single().setIndex)
        assertEquals(0, s.setsDone)
        assertFalse(E.isCompleted(s))
        s = s.after(T0 + sec(50))
        assertEquals(1, s.set)
        assertEquals(20.0, s.weightKg, 0.0)
    }

    @Test fun laterSetsRepeatWhatYouDidAndRestAdjustmentsStick() {
        var s = begin(curl, plank)
        s = E.setReps(s, 11)
        s = E.setWeight(s, 25.0)
        s = E.completeSet(s, T0 + sec(30), rir = 2)
        assertEquals(11, s.reps)
        s = E.setReps(s, 9)
        s = E.skipRest(s, T0 + sec(40))
        assertEquals(9, s.reps)
        assertEquals(25.0, s.weightKg, 0.0)
        assertEquals(DoneSet("leg_curl", 1, 11, 25.0, 0, 2, T0 + sec(30), 0), s.sets.single())
    }

    @Test fun rateLastClamps() {
        val s = E.completeSet(begin(curl), T0 + 1)
        assertNull(s.sets.last().rir)
        assertEquals(4, E.rateLast(s, 9).sets.last().rir)
        assertEquals(0, E.rateLast(s, -1).sets.last().rir)
    }

    @Test fun repSetIsNeverCompletedByTime() {
        var s = E.completeSet(begin(curl), T0 + sec(30))
        val step = E.advance(s, T0 + sec(3600))
        s = step.session
        assertEquals(Phase.WORK, s.phase)
        assertEquals(2, s.set)
        assertEquals(1, s.sets.size)
        assertEquals(listOf(Cue.REST_END), step.cues) // old, but the last end cue is kept
        assertEquals(s, s.after(T0 + sec(7200)))
    }

    @Test fun timedSetRunsOutInFullAndRestStartsAtItsEnd() {
        val s = begin(plank, curl)
        val step = E.advance(s, T0 + sec(40))
        assertEquals(30, step.session.sets.single().seconds)
        assertEquals(T0 + sec(30), step.session.sets.single().at)
        assertEquals(Phase.REST, step.session.phase)
        assertEquals(35, E.secondsLeft(step.session, T0 + sec(40)))
        assertEquals(listOf(Cue.WORK_END), step.cues)
    }

    @Test fun longSleepLogsOnlyTheRunningPlankAndTheNextOneWaits() {
        val step = E.advance(begin(plank, plank, walk), T0 + sec(1200))
        val s = step.session
        assertEquals(1, s.sets.size)
        assertEquals(2, s.set)
        assertTrue(s.isPaused)
        assertEquals(30, E.secondsLeft(s, T0 + sec(1200)))
        assertEquals(listOf(Cue.REST_END), step.cues)
        assertEquals(75, E.elapsedSec(s, T0 + sec(5000))) // waiting is not workout time
        assertEquals(s, s.after(T0 + sec(9999)))
        val resumed = E.togglePause(s, T0 + sec(1300))
        assertEquals(Phase.REST, resumed.after(T0 + sec(1330)).phase)
    }

    @Test fun slightlyLateRestEndStartsTheNextPlankFromTheRestEnd() {
        val s = begin(plank).after(T0 + sec(30)).after(T0 + sec(80))
        assertFalse(s.isPaused)
        assertEquals(2, s.set)
        assertEquals(25, E.secondsLeft(s, T0 + sec(80)))
    }

    @Test fun cardioWithoutRestDoesNotChainThroughASleep() {
        val s = begin(warmupCardio, walk, bike).after(T0 + sec(7200))
        assertEquals(listOf(300), s.sets.map { it.seconds })
        assertEquals(1, s.blockIndex)
        assertTrue(s.isPaused)
    }

    @Test fun walkThatRunsOutWhileAsleepEndsWhenTheWalkEnded() {
        val step = E.advance(begin(walk, cardioOnly = true), T0 + sec(9000))
        assertEquals(Phase.DONE, step.session.phase)
        assertEquals(T0 + sec(1800), step.session.endedAt)
        assertEquals(1800, E.elapsedSec(step.session, T0 + sec(9000)))
        assertEquals(listOf(Cue.WORK_END), step.cues)
        assertTrue(E.isCompleted(step.session))
    }

    @Test fun countdownAndEndCuesComeOnceEach() {
        var s = begin(plank, curl)
        val heard = mutableListOf<Cue>()
        for (ms in 0..sec(30) step 250) {
            val step = E.advance(s, T0 + ms)
            s = step.session
            heard += step.cues
        }
        assertEquals(listOf(Cue.COUNTDOWN, Cue.COUNTDOWN, Cue.COUNTDOWN, Cue.WORK_END), heard)
    }

    @Test fun halfRestCueAndAddRestDoesNotRepeatIt() {
        var s = E.completeSet(begin(curl), T0)
        var step = E.advance(s, T0 + sec(30))
        assertEquals(listOf(Cue.HALF_REST), step.cues)
        s = E.addRest(step.session, 60, T0 + sec(31))
        assertEquals(89, E.secondsLeft(s, T0 + sec(31)))
        step = E.advance(s, T0 + sec(61))
        assertEquals(emptyList<Cue>(), step.cues)
    }

    @Test fun switchSidesAtHalf() {
        val s = begin(sidePlank)
        assertEquals(50, E.secondsLeft(s, T0))
        assertEquals(listOf(Cue.SWITCH_SIDES), E.advance(s, T0 + sec(25)).cues)
        assertEquals(emptyList<Cue>(), E.advance(s, T0 + sec(29)).cues) // too old to say
    }

    @Test fun intervalsGiveHardAndEasyAndTheTimeLeftInThePart() {
        var s = begin(bike)
        val heard = mutableListOf<Pair<Int, Cue>>()
        for (t in 0..599) {
            val step = E.advance(s, T0 + sec(t))
            s = step.session
            step.cues.filter { it == Cue.HARD || it == Cue.EASY }.forEach { heard += t to it }
        }
        assertEquals(listOf(0 to Cue.HARD, 30 to Cue.EASY, 90 to Cue.HARD, 120 to Cue.EASY), heard.take(4))
        assertEquals(12, heard.size) // 6 rounds of 90 s, then an easy finish
        val fresh = begin(bike)
        assertTrue(E.isHard(fresh, T0 + sec(10)))
        assertEquals(20, E.partSecondsLeft(fresh, T0 + sec(10)))
        assertFalse(E.isHard(fresh, T0 + sec(40)))
        assertEquals(50, E.partSecondsLeft(fresh, T0 + sec(40)))
        assertEquals(100, E.partSecondsLeft(fresh, T0 + sec(500))) // last easy part runs into the finish
    }

    @Test fun leavingEarlyLogsTimeDoneAboveTheMinimum() {
        fun walkFor(seconds: Int) = E.finish(begin(walk, cardioOnly = true), T0 + sec(seconds))
        assertTrue(walkFor(29).sets.isEmpty())
        assertEquals(30, walkFor(30).sets.single().seconds)
        assertTrue(E.isCompleted(walkFor(29 * 60)))
        assertTrue(E.isCompleted(walkFor(900)))
        assertFalse(E.isCompleted(walkFor(899)))
        assertTrue(E.skipExercise(begin(plank, curl), T0 + sec(4)).sets.isEmpty())
        assertEquals(5, E.skipExercise(begin(plank, curl), T0 + sec(5)).sets.single().seconds)
        assertEquals(12, E.completeSet(begin(plank), T0 + sec(12)).sets.single().seconds)
        assertEquals(60, E.previousExercise(begin(walk), T0 + sec(60)).sets.single().seconds)
    }

    @Test fun completedNeedsHalfTheRealSets() {
        var s = begin(squat, curl) // 5 real sets
        s = E.completeSet(s, T0 + 1) // warm-up
        for (i in 1..2) s = E.completeSet(E.skipRest(s, T0 + i), T0 + i)
        assertFalse(E.isCompleted(s))
        s = E.completeSet(E.skipRest(s, T0 + 9), T0 + 9)
        assertTrue(E.isCompleted(s))
    }

    @Test fun pauseFreezesTheTimerAndElapsedTime() {
        var s = E.togglePause(begin(plank), T0 + sec(10))
        assertEquals(20, E.secondsLeft(s, T0 + sec(500)))
        assertEquals(10, E.elapsedSec(s, T0 + sec(500)))
        assertEquals(s, s.after(T0 + sec(500)))
        s = E.togglePause(s, T0 + sec(500))
        assertEquals(15, E.secondsLeft(s, T0 + sec(505)))
        assertEquals(15, E.elapsedSec(s, T0 + sec(505)))
    }

    @Test fun clockGoingBackwardsNeverGivesNegativeTimeOrAnEndlessWait() {
        val s = begin(plank)
        assertEquals(0, E.elapsedSec(s, T0 - sec(3600)))
        assertEquals(30, E.secondsLeft(s, T0 - sec(3600)))
        val back = s.after(T0 - sec(3600))
        assertEquals(Phase.REST, back.after(T0 - sec(3570)).phase)
        val paused = E.togglePause(E.togglePause(s, T0), T0 - sec(100))
        assertEquals(0, paused.pausedTotalMs)
        assertTrue(E.finish(s, T0 - sec(100)).endedAt!! >= T0)
    }

    @Test fun finishingAForgottenSessionEndsAtTheLastActivity() {
        val s = E.completeSet(begin(curl), T0 + sec(100))
        assertEquals(T0 + sec(100), E.finish(s.after(T0 + sec(160)), T0 + sec(90_000)).endedAt)
        assertEquals(T0 + sec(200), E.finish(s, T0 + sec(200)).endedAt)
    }

    @Test fun skippingAndGoingBackLogsEachSetOnce() {
        var s = E.completeSet(begin(curl, plank), T0 + 1)
        s = E.skipExercise(s, T0 + 2)
        assertEquals(1, s.blockIndex)
        s = E.previousExercise(s, T0 + 3)
        assertEquals(0, s.blockIndex)
        assertEquals(2, s.set) // the first set not yet done
        s = E.completeSet(s, T0 + 4)
        s = E.previousExercise(s.copy(), T0 + 5)
        s = E.completeSet(E.setReps(s, 5), T0 + 6)
        assertEquals(s.sets.size, s.sets.map { it.blockIndex to it.setIndex }.distinct().size)
    }

    @Test fun skippingTheLastExerciseFinishes() {
        val s = E.skipExercise(begin(curl), T0 + 5)
        assertEquals(Phase.DONE, s.phase)
        assertFalse(E.isCompleted(s))
    }

    @Test fun undoGoesBackToTheSetWithItsValues() {
        var s = E.completeSet(E.setReps(begin(curl), 7), T0 + 1)
        s = E.undoLastSet(s, T0 + 2)
        assertEquals(Phase.WORK, s.phase)
        assertEquals(1, s.set)
        assertEquals(7, s.reps)
        assertTrue(s.sets.isEmpty())
        // Also after the workout ended, and a walk ended by mistake continues.
        s = E.finish(begin(walk, cardioOnly = true), T0 + sec(1000))
        s = E.undoLastSet(s, T0 + sec(1010))
        assertNull(s.endedAt)
        assertEquals(800, E.secondsLeft(s, T0 + sec(1010)))
    }

    @Test fun swapKeepsTheSchemeAndOldIds() {
        var s = E.completeSet(E.skipRest(E.completeSet(begin(squat), T0), T0), T0 + 1)
        s = E.swapExercise(s, "leg_press", { SetStart(weightKg = 80.0) }, T0 + 2)
        assertEquals("leg_press", s.block.exerciseId)
        assertEquals(3, s.block.sets)
        assertEquals(80.0, s.weightKg, 0.0)
        assertEquals(listOf("goblet_squat"), s.block.swaps)
        s = E.completeSet(E.skipRest(s, T0 + 3), T0 + 4)
        assertEquals(listOf("goblet_squat", "goblet_squat", "leg_press"), s.sets.map { it.exerciseId })
        s = E.swapExercise(s, "goblet_squat", starts, T0 + 5)
        assertEquals("goblet_squat", s.shownBlock.exerciseId)
        assertEquals(s, E.swapExercise(s, "plank", starts, T0 + 6))
    }

    @Test fun swapDuringRestBeforeANewExerciseSwapsTheOneShown() {
        var s = E.completeSet(begin(plank.copy(sets = 1), curl), T0 + sec(10))
        s = E.swapExercise(s, "glute_bridge", starts, T0 + sec(11))
        assertEquals("glute_bridge", s.blocks[1].exerciseId)
        assertEquals("plank", s.blocks[0].exerciseId)
    }

    @Test fun nextCueAtGivesTheAlarmTimes() {
        assertEquals(T0 + sec(30), E.nextCueAt(begin(plank), T0))
        val rest = E.completeSet(begin(curl), T0)
        assertEquals(T0 + sec(30), E.nextCueAt(rest, T0))
        assertNull(E.nextCueAt(begin(curl), T0))
    }

    @Test fun weightSteps() {
        val lb = WeightUnit.LB
        assertEquals(25.0, lb.fromKg(lb.stepped(lb.toKg(20.0), 1)), 1e-6)
        assertEquals(10.0, lb.fromKg(lb.warmupWeightKg(lb.toKg(25.0))), 1e-6)
        assertEquals(0.0, lb.warmupWeightKg(lb.toKg(5.0)), 1e-6)
    }

    @Test fun emptyWorkoutIsDone() {
        assertEquals(Phase.DONE, begin().phase)
        assertEquals(Kind.REPS, curl.kind)
    }
}

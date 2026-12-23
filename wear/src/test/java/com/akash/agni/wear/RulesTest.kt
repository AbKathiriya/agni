package com.akash.agni.wear

import com.akash.agni.data.Plan
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.sync.WatchPlan
import com.akash.agni.wear.workout.Ask
import com.akash.agni.wear.workout.Owner
import com.akash.agni.wear.workout.Recording
import com.akash.agni.wear.workout.askFor
import com.akash.agni.wear.workout.mayRunAsHealthService
import com.akash.agni.wear.workout.recordingAction
import com.akash.agni.wear.workout.wakeMs
import com.akash.agni.wear.workout.workoutFor
import com.akash.agni.wear.workout.heartPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RulesTest {

    @Test
    fun anotherAppIsOnlyStoppedWhenHeSaysSo() {
        assertEquals(Recording.SKIP, recordingAction(Owner.OTHER, resumed = false, takeOver = false))
        assertEquals(Recording.START, recordingAction(Owner.OTHER, resumed = false, takeOver = true))
    }

    @Test
    fun aResumeTakesUpOurExerciseAndANewWorkoutStartsItsOwn() {
        assertEquals(Recording.ATTACH, recordingAction(Owner.OURS, resumed = true, takeOver = false))
        assertEquals(Recording.START, recordingAction(Owner.OURS, resumed = false, takeOver = false))
        assertEquals(Recording.START, recordingAction(Owner.NONE, resumed = true, takeOver = false))
    }

    @Test
    fun aPermanentDenialLeadsToTheSettings() {
        assertEquals(Ask.REQUEST, askFor(granted = false, askedBefore = false, showsRationale = false))
        assertEquals(Ask.REQUEST, askFor(granted = false, askedBefore = true, showsRationale = true))
        assertEquals(Ask.SETTINGS, askFor(granted = false, askedBefore = true, showsRationale = false))
        assertEquals(Ask.GRANTED, askFor(granted = true, askedBefore = true, showsRationale = false))
        assertFalse(mayRunAsHealthService(heart = false, activity = false))
    }

    @Test
    fun theWatchStaysAwakeOnlyWhileATimerRuns() {
        val start = SessionEngine.start(Plan.lowerCore, "lower_core", 0) { SetStart() }
        assertEquals(310_000L, wakeMs(start, 0))
        assertNull(wakeMs(SessionEngine.togglePause(start, 1_000), 1_000))
        val reps = SessionEngine.completeSet(start, 300_000)
        assertNull(wakeMs(reps, 300_000))
        val rest = SessionEngine.completeSet(reps, 400_000)
        assertEquals(40_000L, wakeMs(rest, 400_000))
        assertNull(wakeMs(SessionEngine.finish(rest, 401_000), 401_000))
    }

    @Test
    fun theCoachsBlocksAreUsedForTodaysPlanOnly() {
        val blocks = Plan.lowerCore.blocks.take(2)
        val plan = WatchPlan(0, "lower_core", "LB", false, emptyMap(), 1, blocks = blocks)
        assertEquals(blocks, workoutFor("lower_core", plan)!!.blocks)
        assertEquals(Plan.fullBody.blocks, workoutFor("full_body", plan)!!.blocks)
        assertNull(workoutFor("rest", plan))
    }

    @Test
    fun heartPermissionChangesAtApi36() {
        assertEquals("android.permission.BODY_SENSORS", heartPermission(35))
        assertEquals("android.permission.health.READ_HEART_RATE", heartPermission(36))
    }
}

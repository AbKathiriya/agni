package com.akash.agni.wear.widget

import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.sync.WatchPlan
import org.junit.Assert.assertEquals
import org.junit.Test

private const val TODAY = 20_000L

class WidgetStateTest {

    private fun plan(value: String = Plan.lowerCore.id, day: Long = TODAY, done: Boolean = false) =
        WatchPlan(day, value, "LB", done, emptyMap(), sentAt = 1_000)

    private fun state(plan: WatchPlan?, unfinished: Unfinished? = null, finished: Finished? = null) =
        widgetState(plan, TODAY, unfinished, finished)

    @Test fun aWorkoutDay() {
        val ready = WidgetState.Ready(DayKind.LEGS, "Legs", 40, Plan.lowerCore.id)
        assertEquals(ready, state(plan()))
        assertEquals(Face("Legs", "40 min", "Start"), face(ready, small = false))
        assertEquals(Face("Legs", "", "Start · 40 min"), face(ready, small = true))
    }

    @Test fun aWalkDayCanBeStarted() {
        assertEquals(
            WidgetState.Ready(DayKind.WALK, "Long walk", 45, Plan.longWalk.id),
            state(plan(Plan.longWalk.id)),
        )
    }

    @Test fun aRestDay() {
        assertEquals(WidgetState.Rest, state(plan(Plan.REST)))
        assertEquals(null, face(WidgetState.Rest, small = false).button)
    }

    @Test fun doneByThePhone() {
        assertEquals(WidgetState.Done(DayKind.LEGS, "Legs"), state(plan(done = true)))
    }

    @Test fun doneOnTheWatchBeforeThePhoneKnows() {
        assertEquals(WidgetState.Done(DayKind.LEGS, "Legs"), state(plan(), finished = Finished(2_000, TODAY)))
    }

    @Test fun aLaterPlanBeatsTheWatch() {
        assertEquals(DayKind.LEGS, state(plan(), finished = Finished(500, TODAY)).kind)
        assertEquals(WidgetState.Ready::class, state(plan(), finished = Finished(500, TODAY))::class)
    }

    @Test fun yesterdaysWorkoutDoesNotCountForToday() {
        assertEquals(WidgetState.Ready::class, state(plan(), finished = Finished(2_000, TODAY - 1))::class)
    }

    @Test fun aRunningWorkoutComesFirst() {
        val running = Unfinished("Legs + core", Plan.lowerCore.id)
        val expected = WidgetState.Running(DayKind.LEGS, "Legs + core")
        assertEquals(expected, state(plan(done = true), running))
        assertEquals(expected, state(null, running))
        assertEquals("Open", face(expected, small = true).button)
    }

    @Test fun noPlanOrAnOldPlanIsNeverShownAsToday() {
        assertEquals(WidgetState.NoPlan, state(null))
        assertEquals(WidgetState.NoPlan, state(plan(day = TODAY - 1)))
        assertEquals(WidgetState.NoPlan, state(plan(day = TODAY - 1, done = true), finished = Finished(2_000, TODAY)))
        assertEquals("Open Agni", face(WidgetState.NoPlan, small = false).button)
    }
}

package com.akash.agni.ui.today

import com.akash.agni.coach.AdviceKind
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.WorkoutSession
import com.akash.agni.player.Phase
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.ui.poster.DayState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayStateTest {
    private val monday = TodaySample.monday
    private val sunday = monday.minusDays(1)

    @Test fun `a strength day offers to start the advised workout with its first big move`() {
        val ui = todayUi(TodaySample.data())
        assertEquals(TodayMode.WORKOUT, ui.mode)
        assertEquals("Monday", ui.day)
        assertEquals("Legs are\nready.", ui.title)
        assertEquals("Start, 45 min", ui.primary)
        assertEquals("lower_core", ui.planValue)
        assertEquals("goblet_squat", ui.heroExercise)
        assertEquals(DayKind.LEGS, ui.kind)
        assertEquals("410", ui.foodAmount)
        assertEquals("kcal left today", ui.foodCaption)
    }

    @Test fun `a walk day starts the walk and shows the walking man`() {
        val tuesday = monday.plusDays(1)
        val ui = todayUi(TodaySample.data(TodaySample.plan(tuesday, Plan.inclineWalk, headline = "Just walk.")))
        assertEquals(TodayMode.WORKOUT, ui.mode)
        assertEquals("Start, 30 min", ui.primary)
        assertEquals("incline_walk", ui.planValue)
        assertEquals(DayKind.WALK, ui.kind)
        assertNull(ui.heroExercise)
    }

    @Test fun `a sport day logs the activity`() {
        val sport = Plan.activity.copy(title = "Cricket")
        val ui = todayUi(TodaySample.data(TodaySample.plan(workout = sport, headline = "Go and play.")))
        assertEquals(TodayMode.ACTIVITY, ui.mode)
        assertEquals("Log activity", ui.primary)
        assertEquals("Cricket", ui.activityName)
    }

    @Test fun `a rest day counts the days of this week and says what is next`() {
        val plan = TodaySample.plan(sunday, null, AdviceKind.REST_DAY, "Rest well.", "Rest day.")
        // Monday 29 Sep to Saturday 4 Oct.
        val ui = todayUi(TodaySample.data(plan, TodaySample.week(sunday)))
        assertEquals(TodayMode.REST, ui.mode)
        assertEquals("Plan next week", ui.primary)
        assertEquals("6 days done this week. Next up: legs, tomorrow at 6:40.", ui.reason)
    }

    @Test fun `the time of the next workout comes from your own workouts`() {
        val plan = TodaySample.plan(sunday, null, AdviceKind.REST_DAY, "Rest well.", "Rest day.")
        val mondays = (2L..3L).map { TodaySample.done(monday.minusWeeks(it), Plan.lowerCore) }
        val ui = todayUi(TodaySample.data(plan, mondays))
        assertEquals("Muscles grow when you rest. Next up: legs, tomorrow at 6:40.", ui.reason)
    }

    @Test fun `after the workout there is no start button and the next one is named`() {
        val plan = TodaySample.plan(workout = null, kind = AdviceKind.DONE, headline = "Done for today.")
        val ui = todayUi(TodaySample.data(plan, listOf(TodaySample.done(monday, Plan.lowerCore))))
        assertEquals(TodayMode.DONE, ui.mode)
        assertEquals("Legs,\ndone.", ui.title)
        assertNull(ui.primary)
        assertEquals(DayKind.LEGS, ui.kind)
        assertEquals("44 minutes today. Next up: incline walk, tomorrow.", ui.reason)
        assertEquals(DayState.DONE, ui.week.last().state)
    }

    private fun running() = SessionEngine.start(Plan.lowerCore, "lower_core", 0L) { SetStart() }

    @Test fun `a running workout can be resumed, and says where you stopped`() {
        val session = running().copy(blockIndex = 1, set = 2, phase = Phase.WORK)
        val ui = todayUi(TodaySample.data().copy(session = session))
        assertEquals(TodayMode.RESUME, ui.mode)
        assertEquals("Resume workout", ui.primary)
        assertEquals("lower_core", ui.planValue)
        assertEquals("You stopped at set 2 of 3 of goblet squat.", ui.reason)
        assertEquals("goblet_squat", ui.heroExercise)
    }

    @Test fun `a workout that could not be saved says so, and one being saved is not offered`() {
        val session = running().copy(phase = Phase.DONE)
        assertEquals(TodayMode.UNSAVED, todayUi(TodaySample.data().copy(session = session, saveFailed = true)).mode)
        assertEquals(TodayMode.WORKOUT, todayUi(TodaySample.data().copy(session = session)).mode)
    }

    @Test fun `the strip shows seven days, today last, and a skipped workout as missed`() {
        // Wednesday 1 October was planned and not done.
        val wednesday = monday.minusDays(5).toEpochDay()
        val ui = todayUi(TodaySample.data(sessions = TodaySample.week().filter { it.day != wednesday }))
        assertEquals(listOf("Tue", "Wed", "Thu", "Fri", "Sat", "Sun", "Mon"), ui.week.map { it.label })
        assertEquals(
            listOf(DayState.DONE, DayState.MISSED, DayState.DONE, DayState.DONE, DayState.DONE, DayState.DONE, DayState.TODAY),
            ui.week.map { it.state },
        )
    }

    @Test fun `days before you started are not missed`() {
        val data = TodaySample.data(sessions = emptyList<WorkoutSession>())
        val fresh = data.copy(snap = data.snap.copy(settings = data.snap.settings.copy(startDay = monday.toEpochDay())))
        assertTrue(todayUi(fresh).week.none { it.state == DayState.MISSED })
    }

    @Test fun `eating more than the target is said plainly`() {
        val ui = todayUi(TodaySample.data().copy(snap = TodaySample.snapshot(eaten = 2000.0)))
        assertEquals("460", ui.foodAmount)
        assertEquals("kcal over today", ui.foodCaption)
    }

    @Test fun `unknown steps are left out`() {
        assertNull(todayUi(TodaySample.data()).more.steps)
        assertEquals("6,420", todayUi(TodaySample.data().copy(steps = 6420L)).more.steps)
    }

    @Test fun `headlines break where the longer line is shortest`() {
        assertEquals("Legs are\nready.", twoLines("Legs are ready."))
        assertEquals("Whole\nbody day.", twoLines("Whole body day."))
        assertEquals("Just\nwalk.", twoLines("Just walk."))
    }
}

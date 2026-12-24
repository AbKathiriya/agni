package com.akash.agni.widget

import android.appwidget.AppWidgetProviderInfo
import com.akash.agni.coach.AdviceKind
import com.akash.agni.data.Plan
import com.akash.agni.player.Phase
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.ui.today.TodaySample
import com.akash.agni.ui.today.todayUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetStateTest {
    private val monday = TodaySample.monday
    private val food = TodaySample.snapshot()
    private val running = SessionEngine.start(Plan.lowerCore, Plan.valueOf(Plan.lowerCore), 0L) { SetStart() }

    @Test
    fun aPlannedWorkoutCanBeStarted() {
        val s = widgetState(TodaySample.plan(), food, null)
        assertEquals("Legs are ready.", s.title)
        assertEquals("${Plan.lowerCore.title}, 45 min", s.detail)
        assertEquals(WidgetButton("Start", WidgetAction.START), s.button)
        assertEquals(Plan.valueOf(Plan.lowerCore), s.planValue)
        assertEquals(monday.toEpochDay(), s.day)
    }

    @Test
    fun theFoodLinesAreThoseOfTheTodayScreen() {
        val data = TodaySample.data()
        val today = todayUi(data)
        val s = widgetState(data.plan, data.snap, null)
        assertEquals("${today.foodAmount} ${today.foodCaption}", s.food?.left)
        assertEquals("410 kcal left today", s.food?.left)
        assertEquals("68 g protein of 100 g", s.food?.protein)
    }

    @Test
    fun goingOverTheFoodGoalIsSaidPlainly() {
        val s = widgetState(TodaySample.plan(), TodaySample.snapshot(eaten = 1660.0), null)
        assertEquals("120 kcal over today", s.food?.left)
    }

    @Test
    fun aRestDayHasNoButton() {
        val s = widgetState(
            TodaySample.plan(workout = null, kind = AdviceKind.REST_DAY, headline = "Rest today.", planned = null), food, null,
        )
        assertEquals("Rest today.", s.title)
        assertEquals("Rest day", s.detail)
        assertNull(s.button)
        assertEquals("410 kcal left today", s.food?.left)
    }

    @Test
    fun aDoneDayShowsTheMinutesAndNoButton() {
        val s = widgetState(
            TodaySample.plan(workout = null, kind = AdviceKind.DONE), food, null,
            sessions = listOf(TodaySample.done(monday, Plan.lowerCore, length = 44)),
        )
        assertEquals("Legs, done.", s.title)
        assertEquals("44 minutes today.", s.detail)
        assertNull(s.button)
    }

    @Test
    fun aRunningOrPausedWorkoutIsResumed() {
        val paused = SessionEngine.togglePause(running, 1_000L)
        for (session in listOf(running, paused)) {
            val s = widgetState(TodaySample.plan(), food, session)
            assertEquals("Mid workout.", s.title)
            assertEquals("${Plan.lowerCore.title}, 0 sets done", s.detail)
            assertEquals(WidgetButton("Resume", WidgetAction.RESUME), s.button)
            assertEquals(running.planValue, s.planValue)
        }
    }

    @Test
    fun aWorkoutThatCouldNotBeSavedIsNotStartedAgain() {
        val done = running.copy(phase = Phase.DONE)
        assertEquals(WidgetAction.OPEN, widgetState(TodaySample.plan(), food, done, saveFailed = true).button?.action)
        // While it is only being saved, Today does not offer it, and the widget does not either.
        assertEquals("Legs are ready.", widgetState(TodaySample.plan(), food, done).title)
    }

    @Test
    fun anActivityDayOpensTheAppToLogIt() {
        val s = widgetState(TodaySample.plan(workout = Plan.activity.copy(title = "Badminton")), food, null)
        assertEquals("Badminton", s.detail)
        assertEquals(WidgetButton("Log activity", WidgetAction.TODAY), s.button)
    }

    @Test
    fun withoutDataItAsksYouToOpenTheApp() {
        assertEquals(WidgetState.EMPTY, widgetState(null, null, null))
        assertNull(WidgetState.EMPTY.food)
        assertNull(WidgetState.EMPTY.button)
    }

    @Test
    fun aLockScreenShowsNoNumbers() {
        val s = widgetState(TodaySample.plan(), food, null)
        assertEquals(s, s.shownOn(AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN))
        assertEquals(s, s.shownOn(0))
        assertEquals(WidgetState.PRIVATE, s.shownOn(AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD))
        assertNull(WidgetState.PRIVATE.food)
    }

    @Test
    fun aTapNeverStartsASecondWorkoutOrYesterdays() {
        assertEquals("new", startTarget(10, 10, "new", running = null))
        assertEquals("running", startTarget(10, 10, "new", running = "running"))
        assertEquals("running", startTarget(9, 10, "new", running = "running"))
        assertNull(startTarget(9, 10, "old", running = null))
    }

    @Test
    fun theSizesDecideWhatFits() {
        val small = widgetShape(110f, 110f)
        assertEquals(false, small.wide || small.detail || small.protein)
        assertEquals(true, small.tiny)
        assertEquals(false, widgetShape(170f, 180f).tiny)
        assertEquals(true, widgetShape(250f, 110f).wide)
        assertEquals(false, widgetShape(250f, 110f).protein)
        assertEquals(true, widgetShape(250f, 180f).protein)
    }
}

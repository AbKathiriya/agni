package com.akash.agni.coach

import com.akash.agni.data.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.random.Random

class AlertPlannerTest {
    private val legs = Advice(Plan.lowerCore, Plan.lowerCore.id, AdviceKind.PLANNED, "Legs are ready.",
        "Legs last worked on Friday. You slept 7 hours.")

    private fun usual(t: LocalTime) = UsualTime(t, UsualTime.Source.CHOSEN, 0, UsualTime.Confidence.LOW, "")

    private fun ctx(
        now: Instant, log: List<SentAlert> = emptyList(), usual: LocalTime = LocalTime.of(18, 30), advice: Advice = legs,
        workouts: Set<LocalDate> = emptySet(), running: Boolean = false, settings: AlertSettings = AlertSettings(),
    ) = AlertContext(now, LA, advice, usual(usual), log, workouts, running, settings)

    private fun local(i: Instant) = ZonedDateTime.ofInstant(i, LA).toLocalTime()
    private fun sent(day: LocalDate, kind: AlertKind = AlertKind.GYM_SOON, r: AlertResponse = AlertResponse.NONE, hour: Int = 17) =
        SentAlert(at(day, hour, 45), kind, r)
    private fun ignored(n: Int) = (1..n).map { sent(MON.minusDays(it.toLong())) }

    @Test fun fortyFiveMinutesBefore() {
        val a = AlertPlanner.next(ctx(at(MON, 9)))!!
        assertEquals(AlertKind.GYM_SOON, a.kind)
        assertEquals(LocalTime.of(17, 45), local(a.at))
        assertTrue(a.text.startsWith("Legs last worked on Friday. You slept 7 hours."))
        assertEquals(listOf(AlertAction.START, AlertAction.SHORT, AlertAction.TOMORROW), a.actions)
    }

    @Test fun lastCallOnceAnHourAfter() {
        val log = listOf(sent(MON))
        val a = AlertPlanner.next(ctx(at(MON, 18), log))!!
        assertEquals(AlertKind.LAST_CALL, a.kind)
        assertEquals(LocalTime.of(19, 30), local(a.at))
        assertEquals(AlertAction.SHORT, a.actions.first())
        assertNull(AlertPlanner.next(ctx(at(MON, 19, 40), log + sent(MON, AlertKind.LAST_CALL, hour = 18))))
    }

    @Test fun noLastCallInQuietHours() {
        assertNull(AlertPlanner.next(ctx(at(MON, 20), listOf(sent(MON, hour = 19)), usual = LocalTime.of(20, 30))))
    }

    @Test fun nothingOnRestDaysAfterAWorkoutDuringOneOrWhenOff() {
        assertNull(AlertPlanner.next(ctx(at(MON, 9), advice = legs.copy(workout = null))))
        assertNull(AlertPlanner.next(ctx(at(MON, 9), workouts = setOf(MON))))
        assertNull(AlertPlanner.next(ctx(at(MON, 9), running = true)))
        assertNull(AlertPlanner.next(ctx(at(MON, 9), settings = AlertSettings(enabled = false))))
    }

    @Test fun tomorrowStopsTodayAndShowsTwiceAWeek() {
        assertNull(AlertPlanner.next(ctx(at(MON, 18), listOf(sent(MON, r = AlertResponse.TOMORROW)))))
        val twice = listOf(sent(MON, r = AlertResponse.TOMORROW), sent(MON.plusDays(1), r = AlertResponse.TOMORROW))
        val a = AlertPlanner.next(ctx(at(MON.plusDays(2), 9), twice))!!
        assertEquals(listOf(AlertAction.START, AlertAction.SHORT), a.actions)
        // A new week, a new count.
        assertEquals(3, AlertPlanner.next(ctx(at(MON.plusWeeks(1), 9), twice))!!.actions.size)
    }

    @Test fun otherAlertsUseTheDailyLimit() {
        val two = listOf(sent(MON, AlertKind.OTHER, hour = 8), sent(MON, AlertKind.OTHER, hour = 12))
        assertNull(AlertPlanner.next(ctx(at(MON, 14), two)))
    }

    @Test fun afterThreeIgnoredDaysOnlyOneADay() {
        assertNull(AlertPlanner.next(ctx(at(MON, 18), ignored(3) + sent(MON))))
        assertNotNull(AlertPlanner.next(ctx(at(MON, 18), ignored(2) + sent(MON))))
    }

    @Test fun afterEightIgnoredOneQuestionThenSilence() {
        assertEquals(AlertKind.GYM_SOON, AlertPlanner.next(ctx(at(MON, 9), ignored(7)))!!.kind)
        val ask = AlertPlanner.next(ctx(at(MON, 9), ignored(8)))!!
        assertEquals(AlertKind.ASK_TIME, ask.kind)
        assertEquals(listOf(AlertAction.PICK_TIME), ask.actions)
        val asked = ignored(8) + sent(MON, AlertKind.ASK_TIME)
        assertNull(AlertPlanner.next(ctx(at(MON, 18), asked)))
        assertNull(AlertPlanner.next(ctx(at(MON.plusDays(5), 9), asked)))
    }

    @Test fun aTapOrAWorkoutResetsTheCount() {
        val tapped = ignored(8).toMutableList().also { it[0] = it[0].copy(response = AlertResponse.TAPPED) }
        assertEquals(0, AlertPlanner.ignoredDays(tapped, emptySet(), MON, LA))
        assertEquals(2, AlertPlanner.ignoredDays(ignored(8), setOf(MON.minusDays(3)), MON, LA))
        assertEquals(AlertKind.GYM_SOON, AlertPlanner.next(ctx(at(MON, 9), ignored(8), workouts = setOf(MON.minusDays(1))))!!.kind)
    }

    @Test fun welcomeBackOnceAfterAMissedDay() {
        val missed = legs.copy(missed = MON)
        assertEquals(AlertKind.WELCOME_BACK, AlertPlanner.next(ctx(at(MON.plusDays(1), 9), advice = missed))!!.kind)
        val log = listOf(sent(MON.plusDays(1), AlertKind.WELCOME_BACK))
        assertEquals(AlertKind.GYM_SOON, AlertPlanner.next(ctx(at(MON.plusDays(2), 9), log, advice = missed))!!.kind)
    }

    @Test fun textsChangeFromWeekToWeekAndStayShort() {
        val long = legs.copy(reason = "Thighs and hamstrings and glutes worked yesterday. Train the rest today.")
        for (advice in listOf(legs, long, legs.copy(missed = MON.minusDays(1)))) {
            val weeks = (0L..5L).map { AlertPlanner.next(ctx(at(MON.plusWeeks(it), 9), advice = advice))!! }
            weeks.zipWithNext().forEach { (a, b) -> assertNotEquals(a.title, b.title) }
            weeks.forEach { assertTrue(it.text, it.text.length <= 90 && '!' !in it.text) }
        }
    }

    @Test fun quietMorningIsDelayedNotDropped() {
        val a = AlertPlanner.next(ctx(at(MON, 5), usual = LocalTime.of(7, 15)))!!
        assertEquals(LocalTime.of(6, 30), local(a.at))
    }

    @Test fun earlyTrainersGetTheAlertBeforeInTheQuietMorning() {
        val a = AlertPlanner.next(ctx(at(MON, 4, 5), usual = LocalTime.of(6, 40)))!!
        assertEquals(AlertKind.GYM_SOON, a.kind)
        assertEquals(LocalTime.of(5, 55), local(a.at))
        // Only that one: the other quiet hours stay as they are.
        assertNull(AlertPlanner.next(ctx(at(MON, 4, 5), listOf(sent(MON, hour = 5)), usual = LocalTime.of(5, 30))))
        assertNull(AlertPlanner.next(ctx(at(MON, 9), usual = LocalTime.of(22, 30))))
    }

    @Test fun aLateFirstAlertStillGoesOutForAShortWhile() {
        val a = AlertPlanner.next(ctx(at(MON, 18, 40)))!!
        assertEquals(AlertKind.GYM_SOON, a.kind)
        assertEquals(LocalTime.of(18, 40), local(a.at))
        assertTrue(a.title, "6:30" !in a.title)
        assertEquals(AlertKind.LAST_CALL, AlertPlanner.next(ctx(at(MON, 18, 50)))!!.kind)
    }

    @Test fun theQuestionTakesTheLastCallsPlaceWhenTheFirstMomentIsGone() {
        val ask = AlertPlanner.next(ctx(at(MON, 7, 0), ignored(8), usual = LocalTime.of(6, 40)))!!
        assertEquals(AlertKind.ASK_TIME, ask.kind)
        assertEquals(LocalTime.of(7, 40), local(ask.at))
    }

    @Test fun anActivityHasNoShortVersion() {
        val play = Plan.fromValue("activity:Cricket")!!
        val advice = legs.copy(workout = play, planValue = "activity:Cricket")
        assertEquals(listOf(AlertAction.START, AlertAction.TOMORROW), AlertPlanner.next(ctx(at(MON, 9), advice = advice))!!.actions)
        val call = AlertPlanner.next(ctx(at(MON, 18), listOf(sent(MON)), advice = advice))!!
        assertTrue(call.title, "20" !in call.title)
    }

    @Test fun nothingAtNight() {
        assertNull(AlertPlanner.next(ctx(at(MON, 22), usual = LocalTime.of(23, 0))))
        assertNull(AlertPlanner.next(ctx(at(MON.plusDays(1), 1), usual = LocalTime.of(0, 30))))
    }

    @Test fun daylightSavingKeepsTheWallClock() {
        for (day in listOf(LocalDate.of(2027, 3, 14), LocalDate.of(2027, 11, 7))) {
            val a = AlertPlanner.next(ctx(at(day, 4), usual = LocalTime.of(9, 0)))!!
            assertEquals(LocalTime.of(8, 15), local(a.at))
        }
    }

    @Test fun randomMonthsKeepTheRules() {
        val r = Random(11)
        repeat(300) {
            val start = LocalDate.of(2027, 2, 20).plusDays(r.nextInt(300).toLong())
            val log = mutableListOf<SentAlert>()
            val workouts = mutableSetOf<LocalDate>()
            val time = LocalTime.of(r.nextInt(24), r.nextInt(60))
            for (d in 0L..30L) {
                val day = start.plusDays(d)
                val rest = r.nextInt(5) == 0
                if (r.nextInt(4) == 0) log += SentAlert(at(day, 8), AlertKind.OTHER)
                var now = at(day, 4, 1)
                val end = at(day.plusDays(1), 3, 59)
                while (now < end) {
                    val c = ctx(now, log, time, if (rest) legs.copy(workout = null) else legs, workouts)
                    val next = AlertPlanner.next(c)
                    if (next != null) {
                        assertTrue(!rest && day !in workouts)
                        assertTrue(next.at >= now)
                        assertEquals(day, gymDay(next.at, LA))
                        // Only the alert before an early workout may come in the quiet morning.
                        val beforeEarlyWorkout = next.kind != AlertKind.LAST_CALL && local(next.at).hour < 7 &&
                            local(next.at) >= time.minusMinutes(45)
                        assertTrue("$next", beforeEarlyWorkout || !AlertPlanner.isQuiet(local(next.at), c.settings))
                        assertTrue(log.count { gymDay(it.at, LA) == day } < 2)
                        if (next.at <= now.plusSeconds(900)) {
                            log += SentAlert(next.at, next.kind,
                                if (r.nextInt(6) == 0) AlertResponse.entries[r.nextInt(1, 5)] else AlertResponse.NONE)
                        }
                    }
                    if (r.nextInt(400) == 0) workouts += day
                    now = now.plusSeconds(900)
                }
            }
        }
    }
}

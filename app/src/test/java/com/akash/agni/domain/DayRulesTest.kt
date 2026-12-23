package com.akash.agni.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

class DayRulesTest {

    /** A Monday, so that day numbers below are weekdays. */
    private val monday = LocalDate.of(2026, 12, 7).toEpochDay()

    private fun good(i: Int) = DayFacts(monday + i, 2000, 1800.0, meals = 2, anyLog = true, trained = true)
    private fun empty(i: Int) = DayFacts(monday + i, 2000, 0.0, meals = 0, anyLog = false, trained = true)

    /** He logged lunch only (two foods, 700 kcal) for weeks. The update must not take that streak away. */
    @Test
    fun daysBeforeTheNewRulesKeepTheOldRule() {
        fun lunchOnly(i: Int, old: Boolean) =
            DayFacts(monday + i, 2000, 700.0, meals = 1, anyLog = true, trained = true, oldRuleItems = if (old) 2 else null)
        val before = (0..13).map { lunchOnly(it, old = true) }
        assertEquals(14, DayRules.streak(before, monday + 14).streak)
        assertEquals(0, DayRules.streak((0..13).map { lunchOnly(it, old = false) }, monday + 14).streak)
        assertEquals(15, DayRules.streak(before + good(14), monday + 15).streak)
        // One food was never enough.
        assertEquals(0, DayRules.streak(before.map { it.copy(oldRuleItems = 1) }, monday + 14).streak)
    }

    @Test
    fun aCompleteDayNeedsTwoMealsAndAThousandKcal() {
        assertTrue(DayRules.isComplete(2, 1000.0))
        assertFalse(DayRules.isComplete(2, 999.0))
        assertFalse(DayRules.isComplete(1, 2500.0))
    }

    @Test
    fun onlyCompleteDaysBankAndAtMost200() {
        assertEquals(150, DayRules.bankDelta(2000, 2, 1850.0))
        assertEquals(200, DayRules.bankDelta(2000, 2, 1200.0))
        assertEquals(0, DayRules.bankDelta(2000, 1, 1850.0))
        assertEquals(0, DayRules.bankDelta(2000, 3, 900.0))
        assertEquals(0, DayRules.bankDelta(2000, 0, 0.0))
    }

    @Test
    fun anOverspentDaySubtractsInFull() {
        assertEquals(-900, DayRules.bankDelta(2000, 2, 2900.0))
        assertEquals(-900, DayRules.bankDelta(2000, 1, 2900.0))
    }

    @Test
    fun trainingByKindOfDay() {
        assertTrue(DayRules.trained(restDay = true, walkDay = false, hasSession = false, stepsMet = null))
        assertTrue(DayRules.trained(restDay = false, walkDay = true, hasSession = false, stepsMet = true))
        assertTrue(DayRules.trained(restDay = false, walkDay = true, hasSession = true, stepsMet = false))
        assertFalse(DayRules.trained(restDay = false, walkDay = true, hasSession = false, stepsMet = null))
        assertFalse(DayRules.trained(restDay = false, walkDay = false, hasSession = false, stepsMet = true))
    }

    @Test
    fun aMetStepGoalStaysMet() {
        assertNull(DayRules.stepsMet(null, null, 8000, 1))
        assertNull(DayRules.stepsMet(null, 0, 8000, 1))
        assertEquals(false, DayRules.stepsMet(null, 100, 8000, 5))
        assertEquals(true, DayRules.stepsMet(false, 9000, 8000, 2))
        assertEquals(false, DayRules.stepsMet(false, 9000, 8000, 3))
        assertEquals(true, DayRules.stepsMet(true, 9000, 20000, 1))
        assertEquals(false, DayRules.stepsMet(true, 9000, 20000, 0))
    }

    @Test
    fun emptyDaysBeforeTheFirstLogKeepTheFreeze() {
        val result = DayRules.streak(listOf(empty(0), empty(1), good(2), good(3)), today = monday + 3)
        assertEquals(2, result.streak)
        assertEquals(1, result.freezes)
        assertTrue(result.history.none { it.usedFreeze })
    }

    @Test
    fun anEmptyDayAfterTheFirstLogUsesTheFreeze() {
        val result = DayRules.streak(listOf(good(0), empty(1), good(2)), today = monday + 2)
        assertEquals(2, result.streak)
        assertEquals(0, result.freezes)
    }

    @Test
    fun aMilestoneKeepsTheDayItWasReachedAndTheStretchItCovers() {
        val days = (0..8).map { if (it < 7) good(it) else empty(it) }
        val m = DayRules.streak(days, today = monday + 8).milestones.single()
        assertEquals(Milestone(monday + 6, 7, runStart = monday, end = monday + 8), m)
    }

    @Test
    fun bothRunsOfSevenAreMilestones() {
        // Seven good days, two misses (one freeze is earned, one was there), then seven good days again.
        val days = (0..6).map(::good) + (7..9).map(::empty) + (10..16).map(::good)
        val milestones = DayRules.streak(days, today = monday + 16).milestones
        assertEquals(listOf(monday + 6, monday + 16), milestones.map { it.day })
        assertEquals(monday + 10, milestones.last().runStart)
    }

    @Test
    fun midnightIsTheStartOfTheNextDay() {
        val zone = ZoneId.of("America/Los_Angeles")
        assertEquals(60_000L, millisUntilMidnight(ZonedDateTime.of(2026, 12, 23, 23, 59, 0, 0, zone)))
        assertEquals(86_400_000L, millisUntilMidnight(ZonedDateTime.of(2026, 12, 23, 0, 0, 0, 0, zone)))
        // The night the clocks go forward is one hour shorter.
        assertEquals(23 * 3_600_000L, millisUntilMidnight(ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, zone)))
    }

    @Test
    fun theDateChangesWhenTheClockIsReadAgain() {
        var date = LocalDate.of(2026, 12, 23)
        val today = Today { date }
        date = date.plusDays(1)
        assertEquals(LocalDate.of(2026, 12, 23), today.date.value)
        assertEquals(date, today.now())
        assertEquals(date, today.date.value)
    }

    @Test
    fun aShownTodayFollowsTheDateAndAnOpenedDayStays() {
        val today = LocalDate.of(2026, 12, 23)
        val tomorrow = today.plusDays(1)
        assertEquals(tomorrow, DayRules.shownDay(null, tomorrow))

        val yesterday = DayRules.openedAfterShift(null, today, -1)
        assertEquals(today.minusDays(1), yesterday)
        assertEquals(today.minusDays(1), DayRules.shownDay(yesterday, tomorrow))
        // Back to today, or past it, means "today" again.
        assertNull(DayRules.openedAfterShift(yesterday, today, 1))
        assertNull(DayRules.openedAfterShift(null, today, 1))
    }

    @Test
    fun theWeekBankStartsAgainOnMonday() {
        val sunday = LocalDate.ofEpochDay(monday).with(TemporalAdjusters.previous(DayOfWeek.SUNDAY)).toEpochDay()
        val banked = DayFacts(sunday, 2000, 1500.0, 2, anyLog = true, trained = true)
        // 2,300 is over 110% of the target, and Sunday's bank does not pay for it on Monday.
        val big = DayFacts(monday, 2000, 2300.0, 2, anyLog = true, trained = true)
        assertFalse(DayRules.streak(listOf(banked, big), today = monday + 1).history.last().onTrack)
    }
}

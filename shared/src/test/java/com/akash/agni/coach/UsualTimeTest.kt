package com.akash.agni.coach

import com.akash.agni.data.Plan
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class UsualTimeTest {
    private val walk = Plan.inclineWalk
    private fun learn(vararg s: PastSession, day: java.time.LocalDate = MON) = UsualTime.learn(day, s.toList(), LA)

    @Test fun medianOfTheSameWeekday() {
        val u = learn(done(MON.minusWeeks(1), walk, 18, 30), done(MON.minusWeeks(2), walk, 18, 40),
            done(MON.minusWeeks(3), walk, 20, 0), done(MON.minusDays(1), walk, 7, 0))
        assertEquals(LocalTime.of(18, 40), u.time)
        assertEquals(UsualTime.Source.WEEKDAY, u.source)
        assertEquals("You usually start at 6:40 pm on Mondays.", u.sentence)
    }

    @Test fun oneMondayFallsBackToWeekdaysThenToTheChosenTime() {
        val weekdays = arrayOf(done(MON.minusWeeks(1), walk, 17, 0), done(MON.minusDays(4), walk, 17, 0),
            done(MON.minusDays(5), walk, 18, 0), done(MON.minusDays(6), walk, 18, 0))
        val u = learn(*weekdays)
        assertEquals(UsualTime.Source.SAME_DAY_TYPE, u.source)
        assertEquals(LocalTime.of(17, 30), u.time)
        val three = learn(*weekdays.copyOf(3).requireNoNulls())
        assertEquals(UsualTime.Source.CHOSEN, three.source)
        assertEquals(LocalTime.of(18, 30), three.time)
        assertEquals(UsualTime.Confidence.LOW, three.confidence)
    }

    @Test fun weekendsDoNotTeachWeekdays() {
        val weekend = (1..4).map { done(MON.minusWeeks(it.toLong()).minusDays(1), walk, 9, 0) }
        assertEquals(UsualTime.Source.CHOSEN, UsualTime.learn(MON, weekend, LA).source)
    }

    @Test fun olderThanEightWeeksAndUnfinishedAreIgnored() {
        val old = learn(done(MON.minusWeeks(9), walk, 6, 0), done(MON.minusWeeks(10), walk, 6, 0),
            done(MON.minusWeeks(1), walk, 6, 0).copy(completed = false), done(MON.minusWeeks(2), walk, 6, 0).copy(completed = false))
        assertEquals(UsualTime.Source.CHOSEN, old.source)
    }

    @Test fun aroundMidnight() {
        // 23:50 on Monday and 00:10 the night after are 20 minutes apart, and both are Monday evenings.
        val u = learn(done(MON.minusWeeks(1), walk, 23, 50), done(MON.minusWeeks(2).plusDays(1), walk, 0, 10))
        assertEquals(LocalTime.MIDNIGHT, u.time)
        assertEquals(UsualTime.Source.WEEKDAY, u.source)
    }

    @Test fun wallClockTimeSurvivesDaylightSaving() {
        // California springs forward on 14 March 2027: 18:30 before and after is the same habit.
        val monday = java.time.LocalDate.of(2027, 3, 22)
        val u = UsualTime.learn(monday, listOf(done(monday.minusWeeks(1), walk), done(monday.minusWeeks(2), walk)), LA)
        assertEquals(LocalTime.of(18, 30), u.time)
    }

    @Test fun twoSessionsOnADayCountTheFirst() {
        val u = learn(done(MON.minusWeeks(1), walk, 18, 0), done(MON.minusWeeks(1), walk, 21, 0), done(MON.minusWeeks(2), walk, 18, 0))
        assertEquals(LocalTime.of(18, 0), u.time)
        assertEquals(2, u.samples)
    }
}

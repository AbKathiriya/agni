package com.akash.agni.coach

import com.akash.agni.data.CoachSettings
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private val zone = ZoneId.of("America/Los_Angeles")
    private val monday = LocalDate.of(2027, 1, 4)
    private fun at(hour: Int, minute: Int = 0): Instant = LocalDateTime.of(monday, LocalTime.of(hour, minute)).atZone(zone).toInstant()
    private val logged = (1L..4L).associate { monday.minusDays(it) to 2 }
    private val on = CoachSettings(mealReminder = true)

    private fun kinds(
        now: Instant = at(9), coach: CoachSettings = on, meals: Map<LocalDate, Int> = logged,
        weighed: List<LocalDate> = listOf(monday.minusDays(7)), sent: Set<ReminderKind> = emptySet(),
    ) = Reminders.next(now, zone, coach, meals, weighed, sent).map { it.kind }

    @Test fun bothAreDueOnTheirDay() {
        val out = Reminders.next(at(9), zone, on, logged, listOf(monday.minusDays(7)), emptySet())
        assertEquals(listOf(ReminderKind.WEIGH, ReminderKind.MEAL), out.map { it.kind })
        assertEquals("due now", at(9), out[0].at)
        assertEquals(at(20, 45), out[1].at)
    }

    @Test fun dinnerNeedsAHabitAndAGap() {
        assertTrue(ReminderKind.MEAL !in kinds(meals = logged - monday.minusDays(1)))
        assertTrue(ReminderKind.MEAL !in kinds(meals = logged + (monday to 2)))
        assertTrue(ReminderKind.MEAL in kinds(meals = logged + (monday to 1)))
        assertTrue(ReminderKind.MEAL !in kinds(coach = CoachSettings()))
        assertTrue(ReminderKind.MEAL !in kinds(sent = setOf(ReminderKind.MEAL)))
        assertTrue(ReminderKind.MEAL !in kinds(now = at(22)))
    }

    @Test fun weighInOnlyOnItsDayInTheMorning() {
        assertTrue(ReminderKind.WEIGH !in kinds(weighed = listOf(monday.minusDays(6))))
        assertTrue(ReminderKind.WEIGH !in kinds(weighed = listOf(monday.minusDays(7), monday)))
        assertTrue(ReminderKind.WEIGH !in kinds(now = at(12)))
        assertTrue(ReminderKind.WEIGH !in kinds(weighed = emptyList()))
    }

    @Test fun theUsualWeighDayIsTheMostFrequentOne() {
        val days = listOf(monday.minusDays(7), monday.minusDays(14), monday.minusDays(3))
        assertEquals(DayOfWeek.MONDAY, Reminders.usualWeighDay(days, monday))
        assertNull(Reminders.usualWeighDay(listOf(monday.minusWeeks(9)), monday))
    }

    @Test fun sleepSpansCountOverlapsOnce() {
        val t = at(0)
        fun h(n: Long) = t.plusSeconds(n * 3600)
        assertEquals(8.0, SleepHours.of(listOf(h(0) to h(6), h(1) to h(7), h(8) to h(9)))!!, 1e-9)
        assertNull(SleepHours.of(emptyList()))
    }
}

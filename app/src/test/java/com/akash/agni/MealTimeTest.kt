package com.akash.agni

import com.akash.agni.data.Meal
import com.akash.agni.domain.MealTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MealTimeTest {

    private val zone = ZoneId.of("America/Los_Angeles")
    private val today = LocalDate.of(2026, 12, 23)
    private val loggedAt = today.atTime(21, 40).atZone(zone).toInstant()

    private fun of(day: LocalDate, meal: Meal) =
        LocalDateTime.ofInstant(MealTime.of(day.toEpochDay(), meal, loggedAt.toEpochMilli(), zone), zone)

    @Test
    fun aMealLoggedOnItsDayKeepsTheTimeOfLogging() =
        assertEquals(today.atTime(21, 40), of(today, Meal.BREAKFAST))

    @Test
    fun aMealForAnotherDayGetsThatDayAndAUsualTime() {
        val yesterday = today.minusDays(1)
        assertEquals(yesterday.atTime(8, 0), of(yesterday, Meal.BREAKFAST))
        assertEquals(yesterday.atTime(13, 0), of(yesterday, Meal.LUNCH))
        assertEquals(yesterday.atTime(17, 0), of(yesterday, Meal.SNACKS))
        assertEquals(yesterday.atTime(20, 0), of(yesterday, Meal.DINNER))
    }
}

package com.akash.agni.domain

import com.akash.agni.data.Meal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * When a logged meal was eaten, for Health Connect. A meal logged on its own day keeps the time of
 * logging; one added to another day gets a usual time for that meal, so it lands on the right date.
 */
object MealTime {

    fun usual(meal: Meal): LocalTime = when (meal) {
        Meal.BREAKFAST -> LocalTime.of(8, 0)
        Meal.LUNCH -> LocalTime.of(13, 0)
        Meal.SNACKS -> LocalTime.of(17, 0)
        Meal.DINNER -> LocalTime.of(20, 0)
    }

    fun of(day: Long, meal: Meal, loggedAt: Long, zone: ZoneId): Instant {
        val date = LocalDate.ofEpochDay(day)
        val logged = Instant.ofEpochMilli(loggedAt)
        return if (logged.atZone(zone).toLocalDate() == date) logged else date.atTime(usual(meal)).atZone(zone).toInstant()
    }
}

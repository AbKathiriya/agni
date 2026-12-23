package com.akash.agni.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PlanTest {

    /** Ids that can be in his database (set_logs, workout_sessions, plan changes). Add to these lists, never remove. */
    private val exerciseIdsInHistory = listOf(
        "bike_warmup", "goblet_squat", "db_rdl", "walking_lunge", "cable_pull_through", "leg_curl", "leg_press",
        "step_up", "glute_bridge", "lat_pulldown", "db_bench", "cable_row", "db_shoulder_press", "db_row",
        "incline_pushup", "dead_bug", "plank", "side_plank", "pallof_press", "bird_dog", "bike_intervals",
        "stair_climber", "incline_walk", "free_activity", "long_walk",
    )
    private val workoutIdsInHistory = listOf("lower_core", "upper_cond", "full_body", "incline_walk", "long_walk", "activity")

    /** Any Monday: the weekly plan depends only on the day of the week. */
    private val monday = LocalDate.of(2026, 1, 5)

    @Test
    fun everyIdInHistoryStillExists() {
        exerciseIdsInHistory.forEach { assertNotNull("exercise $it", Exercises.byId[it]) }
        workoutIdsInHistory.forEach { assertNotNull("workout $it", Plan.byId[it]) }
    }

    @Test
    fun idsAreUnique() {
        assertEquals(Exercises.all.size, Exercises.byId.size)
        assertEquals(Plan.all.size, Plan.byId.size)
    }

    @Test
    fun everyBlockPointsAtAnExercise() {
        Plan.all.flatMap { it.blocks }.forEach { assertNotNull(it.exerciseId, Exercises.byId[it.exerciseId]) }
    }

    @Test
    fun everyWeekday() {
        val week = mapOf(
            DayOfWeek.MONDAY to "lower_core",
            DayOfWeek.TUESDAY to "incline_walk",
            DayOfWeek.WEDNESDAY to "upper_cond",
            DayOfWeek.THURSDAY to "incline_walk",
            DayOfWeek.FRIDAY to "full_body",
            DayOfWeek.SATURDAY to "long_walk",
            DayOfWeek.SUNDAY to null,
        )
        DayOfWeek.entries.forEach { day ->
            assertEquals(day.name, week[day], Plan.forDay(day)?.id)
            val date = monday.plusDays(day.value - 1L)
            assertEquals(day.name, week[day], Plan.forDate(date, emptyMap())?.id)
        }
    }

    @Test
    fun aChangeReplacesOnlyItsOwnDay() {
        val changes = mapOf(monday.toEpochDay() to "full_body")
        assertEquals("full_body", Plan.forDate(monday, changes)?.id)
        assertEquals("lower_core", Plan.forDate(monday.plusWeeks(1), changes)?.id)
    }

    @Test
    fun aChangeCanBeAnActivityOrRest() {
        val activity = Plan.forDate(monday, mapOf(monday.toEpochDay() to "activity:Badminton"))!!
        assertEquals("activity", activity.id)
        assertEquals("Badminton", activity.title)
        assertNull(Plan.forDate(monday, mapOf(monday.toEpochDay() to Plan.REST)))
    }

    @Test
    fun anUnknownChangeFallsBackToTheUsualPlan() {
        assertEquals("lower_core", Plan.forDate(monday, mapOf(monday.toEpochDay() to "removed_workout"))?.id)
        assertNull(Plan.forDate(monday.plusDays(6), mapOf(monday.plusDays(6).toEpochDay() to "removed_workout")))
    }

    @Test
    fun valuesRoundTrip() {
        (Plan.all + listOf(Plan.activity.copy(title = "Cricket"), null)).forEach { w ->
            val back = Plan.fromValue(Plan.valueOf(w))
            assertEquals(w?.id, back?.id)
            assertEquals(w?.title, back?.title)
        }
        assertEquals("activity:Cricket", Plan.valueOf(Plan.activity.copy(title = "Cricket")))
        assertEquals("rest", Plan.valueOf(null))
        assertEquals("Your activity", Plan.fromValue("activity:")?.title)
        assertNull(Plan.fromValue("removed_workout"))
    }

    @Test
    fun repExercisesHaveAUsableRange() {
        val reps = Plan.all.flatMap { it.blocks }.filter { it.kind == Kind.REPS }
        reps.forEach { assertTrue(it.exerciseId, it.sets > 0 && it.repsMin > 0) }
    }
}

package com.akash.agni

import com.akash.agni.coach.PastSession
import com.akash.agni.coach.SessionKind
import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.GoalType
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.SetLog
import com.akash.agni.data.Settings
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.WorkoutSession
import com.akash.agni.data.weight
import com.akash.agni.ui.week.historyItems
import com.akash.agni.ui.week.library
import com.akash.agni.ui.week.planLine
import com.akash.agni.ui.week.prescriptionLine
import com.akash.agni.ui.week.weekRows
import com.akash.agni.ui.you.goalAmount
import com.akash.agni.ui.you.goalLine
import com.akash.agni.ui.you.rewardName
import com.akash.agni.ui.you.toGo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class WeekModelTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val monday = LocalDate.of(2026, 12, 14)
    private fun millis(date: LocalDate, hour: Int, minute: Int) =
        date.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun past(date: LocalDate) = PastSession(
        day = date, workoutId = Plan.lowerCore.id, kind = SessionKind.STRENGTH,
        startedAt = date.atTime(18, 40).toInstant(ZoneOffset.UTC), endedAt = date.atTime(19, 20).toInstant(ZoneOffset.UTC),
    )

    @Test fun sevenDaysWithTheSetsOfThisPlanWeek() {
        val rows = weekRows(monday, emptyMap(), monday, emptyList(), emptyList(), zone)
        assertEquals(7, rows.size)
        assertEquals("Mon", rows.first().shortDay)
        // Week 1: two sets of each move.
        assertTrue(rows.first().workout!!.blocks.filter { it.kind != Kind.CARDIO }.all { it.sets <= 2 })
        val sunday = rows.last()
        assertEquals("Rest", sunday.title)
        assertEquals(DayKind.REST, sunday.kind)
        assertNull(sunday.time)
        // Nothing learned yet: no time is made up.
        assertNull(rows.first().time)
    }

    @Test fun timesComeFromYourOwnStarts() {
        val past = (1L..4L).map { past(monday.minusWeeks(it)) }
        val rows = weekRows(monday, emptyMap(), monday.minusWeeks(5), past, emptyList(), zone)
        assertEquals("6:40", rows.first().time)
    }

    @Test fun changesAndFinishedWorkoutsShow() {
        val overrides = mapOf(monday.plusDays(1).toEpochDay() to "activity:Cricket")
        val session = WorkoutSession(
            day = monday.toEpochDay(), workoutId = Plan.lowerCore.id, title = "Legs + core",
            startedAt = millis(monday, 18, 0), endedAt = millis(monday, 18, 42), kcal = 310.4,
        )
        val rows = weekRows(monday, overrides, monday, emptyList(), listOf(session), zone) { "12.5 kg" }
        assertEquals("Cricket", rows[1].title)
        assertEquals("Done: 42 min, 310 kcal", rows[0].done)
        assertNull(rows[1].done)
        assertTrue(rows[0].detail.endsWith("12.5 kg last time."))
    }

    @Test fun planLineSaysTrueThingsPerWeek() {
        val start = LocalDate.of(2026, 12, 7)
        assertEquals("Week 1 of the plan. Two sets of each move until 21 Dec, then up to three.", planLine(start, start))
        assertEquals("Week 3 of the plan. The next easier week starts 18 Jan.", planLine(start, start.plusWeeks(2)))
        assertEquals("Week 7 of the plan. An easier week: about half the sets, same weights.", planLine(start, start.plusWeeks(6)))
        assertTrue(planLine(start, start.plusWeeks(7)).contains("2 fewer reps"))
    }

    @Test fun historyListsSetsInYourUnitWithSource() {
        val agni = WorkoutSession(
            id = 1, day = monday.toEpochDay(), workoutId = Plan.lowerCore.id, title = "Legs + core",
            startedAt = millis(monday, 18, 40), endedAt = millis(monday, 19, 22), kcal = 300.0, avgHr = 128,
        )
        val watch = agni.copy(id = 2, externalId = "x", source = "Samsung Health", avgHr = null, completed = false)
        val sets = listOf(
            SetLog(sessionId = 1, exerciseId = "goblet_squat", setIndex = 0, reps = 10, weightKg = 5.0, seconds = 0, day = 0),
            SetLog(sessionId = 1, exerciseId = "goblet_squat", setIndex = 1, reps = 12, weightKg = 10.0, seconds = 0, day = 0, rir = 1),
            SetLog(sessionId = 1, exerciseId = "plank", setIndex = 1, reps = 0, weightKg = 0.0, seconds = 30, day = 0, rir = 4),
        )
        val lb = Settings(weightUnit = WeightUnit.LB)
        val (a, w) = historyItems(listOf(agni, watch), sets, zone, lb::weight)
        assertEquals("Mon 14 Dec, 6:40 PM · 42 min · Completed", a.summary)
        assertEquals("300 kcal · 128 bpm average", a.stats)
        assertEquals("Done in Agni", a.source)
        assertEquals(listOf("Warm-up: 11 lb × 10", "Set 1: 22 lb × 12, 1 rep left"), a.sets.first().lines)
        assertEquals(listOf("Set 1: 30 s, 4 or more reps left"), a.sets.last().lines)
        assertEquals("From Samsung Health", w.source)
        assertTrue(w.summary.endsWith("Logged"))
    }

    @Test fun theLibraryHasEveryExerciseOnce() {
        val ids = library().flatMap { g -> g.exercises.map { it.first } }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(Exercises.all.map { it.id }.toSet() - "free_activity", ids.toSet())
    }

    @Test fun prescriptions() {
        assertEquals("2 × 8–10 each side", prescriptionLine(Kind.REPS, 2, 8, 10, 0, true))
        assertEquals("3 × 30 s", prescriptionLine(Kind.TIMED, 3, 0, 0, 30, false))
        assertEquals("10 min", prescriptionLine(Kind.CARDIO, 1, 0, 0, 600, false))
    }

    @Test fun rewardWordsFollowYourUnits() {
        val lb = Settings(weightUnit = WeightUnit.LB)
        assertEquals("11 lb down", goalLine(GoalType.WEIGHT_DOWN_KG, 5.0, lb::goalAmount))
        assertEquals("5 kg down", goalLine(GoalType.WEIGHT_DOWN_KG, 5.0, Settings()::goalAmount))
        assertEquals("1 more workout", toGo(GoalType.WORKOUTS, 24.0, 25.0, lb::goalAmount))
        assertEquals("0.5″ more off your waist", toGo(GoalType.WAIST_DOWN_IN, 1.5, 2.0, lb::goalAmount))
        assertNull(rewardName("Tap to name your reward"))
        assertNotNull(rewardName("New shoes"))
    }
}

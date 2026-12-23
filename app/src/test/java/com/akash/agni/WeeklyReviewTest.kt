package com.akash.agni

import com.akash.agni.domain.LiftSet
import com.akash.agni.domain.ReviewAction
import com.akash.agni.domain.ReviewDay
import com.akash.agni.domain.WeeklyReview
import com.akash.agni.domain.WeightTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeeklyReviewTest {
    private val monday = LocalDate.of(2026, 12, 14)

    /** A week where everything went to plan: 3 strength days, 3 walks, one rest day. */
    private fun week(change: (Int, ReviewDay) -> ReviewDay = { _, d -> d }) = (0..6).map { i ->
        val strength = i == 0 || i == 2 || i == 4
        change(
            i,
            ReviewDay(
                date = monday.plusDays(i.toLong()), kcal = 1500.0, protein = 110.0, meals = 3, target = 1540,
                planned = i != 6, strengthPlanned = strength, done = i != 6,
                strengthDone = if (strength) 1 else 0, steps = 9000,
            ),
        )
    }

    private fun review(days: List<ReviewDay>, trend: WeightTrend? = null) =
        WeeklyReview.of(days, proteinTarget = 100, stepGoal = 8000, floorKcal = 1500, trend = trend)

    private val tooFast = WeightTrend(1.2, 1.5)
    private val flat = WeightTrend(0.0, 0.0)

    @Test fun aGoodWeekSaysKeepGoing() {
        val r = review(week())!!
        assertEquals(ReviewAction.KEEP_GOING, r.action)
        assertEquals(1500, r.avgKcal)
        assertEquals(1540, r.avgTarget)
        assertEquals(7, r.proteinDays)
        assertEquals(6 to 6, r.workoutsDone to r.workoutsPlanned)
        assertEquals(3 to 3, r.strengthDone to r.strengthPlanned)
        assertEquals(monday to monday.plusDays(6), r.from to r.to)
    }

    @Test fun losingTooFastComesFirst() {
        // Also no food logged and no workouts: safety still wins.
        val days = week { _, d -> d.copy(meals = 0, kcal = 0.0, strengthDone = 0, done = d.date == monday) }
        assertEquals(ReviewAction.SLOW_DOWN, review(days, tooFast)!!.action)
    }

    @Test fun eatingTooLittleIsSafetyEvenWhenNoDayCountsAsComplete() {
        val days = week { _, d -> d.copy(kcal = 900.0, meals = 2) }
        assertEquals(ReviewAction.SLOW_DOWN, review(days)!!.action)
    }

    @Test fun aLittleUnderTheTargetIsNotTooLittle() {
        val days = week { _, d -> d.copy(kcal = 1200.0) }
        assertEquals(ReviewAction.KEEP_GOING, review(days)!!.action)
    }

    @Test fun fewFullDaysAskForLogging() {
        val days = week { i, d -> if (i < 3) d else d.copy(meals = 0, kcal = 0.0, strengthDone = 0) }
        val r = review(days)!!
        assertEquals(ReviewAction.LOG_FOOD, r.action)
        assertEquals(3, r.completeDays)
    }

    @Test fun aFirstWeekOfTwoDaysIsNotALoggingGap() {
        assertEquals(ReviewAction.KEEP_GOING, review(week().take(2))!!.action)
    }

    @Test fun missedStrengthComesBeforeProtein() {
        val days = week { i, d -> d.copy(protein = 40.0, strengthDone = if (i == 0) 1 else 0) }
        assertEquals(ReviewAction.STRENGTH, review(days)!!.action)
    }

    @Test fun lowProteinComesBeforeSteps() {
        val days = week { _, d -> d.copy(protein = 60.0, steps = 3000) }
        assertEquals(ReviewAction.PROTEIN, review(days)!!.action)
    }

    @Test fun fewStepsAreNamed() {
        assertEquals(ReviewAction.STEPS, review(week { _, d -> d.copy(steps = 4000) })!!.action)
        // Unknown steps say nothing.
        assertEquals(ReviewAction.KEEP_GOING, review(week { _, d -> d.copy(steps = null) })!!.action)
    }

    @Test fun aPlateauNearTheFloorMeansMoreSteps() {
        val atFloor = week { _, d -> d.copy(target = 1550) }
        assertEquals(ReviewAction.PLATEAU, review(atFloor, flat)!!.action)
        val roomLeft = week { _, d -> d.copy(target = 1900, kcal = 1850.0) }
        assertEquals(ReviewAction.KEEP_GOING, review(roomLeft, flat)!!.action)
    }

    @Test fun anEmptyWeekHasNoReview() {
        assertNull(review(emptyList()))
        assertNull(review(week { _, d -> d.copy(meals = 0, kcal = 0.0, done = false, strengthDone = 0) }))
    }

    @Test fun lastWeekIsTheFinishedMondayToSundayAlsoAcrossAYear() {
        val week = WeeklyReview.lastWeek(LocalDate.of(2027, 1, 6))
        assertEquals(LocalDate.of(2026, 12, 28), week.start)
        assertEquals(LocalDate.of(2027, 1, 3), week.endInclusive)
    }

    @Test fun itOpensByItselfOnceOnAMonday() {
        assertTrue(WeeklyReview.opensByItself(monday, seen = null))
        assertTrue(WeeklyReview.opensByItself(monday, seen = monday.minusDays(7)))
        assertFalse(WeeklyReview.opensByItself(monday, seen = monday))
        assertFalse(WeeklyReview.opensByItself(monday.plusDays(1), seen = null))
    }

    @Test fun theBestLiftIsTheOneThatGrewMost() {
        val sets = listOf(
            LiftSet("leg_press", 1, 1, 10, 50.0),
            LiftSet("goblet_squat", 1, 1, 10, 10.0),
            LiftSet("leg_press", 10, 1, 10, 52.0),
            LiftSet("goblet_squat", 10, 1, 10, 14.0),
        )
        assertEquals("goblet_squat", WeeklyReview.bestLift(sets, 8, 14)!!.exerciseId)
    }

    @Test fun withoutGrowthTheStrongestSetIsNamedAndWarmUpsDoNotCount() {
        val sets = listOf(
            LiftSet("goblet_squat", 10, 0, 10, 100.0),
            LiftSet("goblet_squat", 10, 1, 10, 10.0),
            LiftSet("leg_press", 10, 1, 8, 40.0),
            LiftSet("plank", 10, 1, 0, 0.0),
        )
        assertEquals("leg_press", WeeklyReview.bestLift(sets, 8, 14)!!.exerciseId)
        assertNull(WeeklyReview.bestLift(sets, 20, 27))
    }
}

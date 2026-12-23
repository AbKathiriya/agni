package com.akash.agni

import com.akash.agni.domain.OverlapRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Times are in minutes; the rule only compares them. */
class OverlapRuleTest {

    private fun best(vararg spans: Pair<Long, Long>, start: Long, end: Long) =
        OverlapRule.bestMatch(spans.toList(), start, end, { it.first }, { it.second })

    @Test
    fun oneSharedMinuteIsNotTheSameWorkout() = assertFalse(OverlapRule.sameWorkout(0, 45, 44, 75))

    @Test
    fun halfOfTheShorterWorkoutIsEnough() {
        assertTrue(OverlapRule.sameWorkout(0, 45, 35, 55)) // 10 of 20 minutes
        assertFalse(OverlapRule.sameWorkout(0, 45, 36, 56)) // 9 of 20 minutes
    }

    @Test
    fun aShortRecordingInsideALongOneMatches() = assertTrue(OverlapRule.sameWorkout(0, 60, 20, 30))

    @Test
    fun workoutsApartDoNotMatch() = assertFalse(OverlapRule.sameWorkout(0, 30, 40, 70))

    @Test
    fun anEmptyRecordingMatchesOnlyItself() {
        assertTrue(OverlapRule.sameWorkout(5, 5, 5, 5))
        assertFalse(OverlapRule.sameWorkout(0, 45, 5, 5))
    }

    @Test
    fun theLargestOverlapWins() {
        assertEquals(30L to 80L, best(0L to 40L, 30L to 80L, start = 25, end = 70))
        assertNull(best(0L to 40L, start = 39, end = 70))
    }

    @Test
    fun aMissingCalorieNumberIsFilled() {
        assertEquals(200.0, OverlapRule.mergedKcal(null, 200.0, 0, 45, 30, 45))
        assertNull(OverlapRule.mergedKcal(null, null, 0, 45, 0, 45))
    }

    @Test
    fun caloriesNeverGoDown() {
        assertEquals(300.0, OverlapRule.mergedKcal(300.0, 100.0, 0, 45, 0, 45))
        assertEquals(300.0, OverlapRule.mergedKcal(300.0, null, 0, 45, 0, 45))
    }

    @Test
    fun caloriesGoUpOnlyWhenTheOtherRecordingCoversTheWorkout() {
        assertEquals(320.0, OverlapRule.mergedKcal(90.0, 320.0, 0, 45, 1, 46))
        assertEquals(90.0, OverlapRule.mergedKcal(90.0, 320.0, 0, 45, 20, 90))
    }
}

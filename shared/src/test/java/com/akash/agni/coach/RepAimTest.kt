package com.akash.agni.coach

import com.akash.agni.data.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class RepAimTest {
    private val kg = WeightUnit.LB.toKg(20.0)
    private fun did(reps: Int, rir: Int? = null, weight: Double = kg) = RepAim.Before(reps, weight, rir)

    @Test
    fun oneMoreThanLastTime() {
        assertEquals(12, RepAim.aim(did(11), kg, 10, 15))
        assertEquals(12, RepAim.aim(did(11, rir = 2), kg, 10, 15))
    }

    @Test
    fun twoMoreWhenThreeOrMoreWereLeft() {
        assertEquals(13, RepAim.aim(did(11, rir = 3), kg, 10, 15))
        assertEquals(13, RepAim.aim(did(11, rir = 4), kg, 10, 15))
    }

    @Test
    fun staysBetweenTheBottomOfTheRangeAndTheGoal() {
        assertEquals(15, RepAim.aim(did(15, rir = 4), kg, 10, 15))
        assertEquals(15, RepAim.aim(did(19), kg, 10, 15))
        assertEquals(10, RepAim.aim(did(6), kg, 10, 15))
    }

    @Test
    fun startsAtTheBottomTheFirstTimeAndAfterGoingHeavier() {
        assertEquals(10, RepAim.aim(null, kg, 10, 15))
        assertEquals(10, RepAim.aim(did(14), WeightUnit.LB.toKg(25.0), 10, 15))
        assertEquals(12, RepAim.aim(did(11), WeightUnit.LB.toKg(15.0), 10, 15))
    }

    @Test
    fun anEasyDayAsksForNoMoreThanLastTime() {
        assertEquals(11, RepAim.aim(did(11), kg, bottom = 10, goal = 20, easy = true))
        assertEquals(10, RepAim.aim(did(11), WeightUnit.LB.toKg(15.0), bottom = 10, goal = 20, easy = true))
    }

    @Test
    fun theLineNamesTheSameNumberAsTheAim() {
        val coaching = RepAim.Coaching("unused", 15, WeightUnit.LB.toKg(25.0), building = true)
        assertEquals(
            "You did 11. Try 12. At 15 on every set you go up to 25 lb.",
            RepAim.line(coaching, did(11), kg, 12, WeightUnit.LB),
        )
        assertEquals(
            "You did 8. Try 9. Build up to 12 on every set.",
            RepAim.line(RepAim.Coaching("unused", 12, building = true), did(8, weight = 0.0), 0.0, 9, WeightUnit.LB),
        )
    }

    @Test
    fun otherConclusionsKeepTheirOwnWords() {
        val coaching = RepAim.Coaching("Easier week. Stay at 20 lb.", 15)
        assertEquals("Easier week. Stay at 20 lb.", RepAim.line(coaching, did(11), kg, 12, WeightUnit.LB))
    }
}

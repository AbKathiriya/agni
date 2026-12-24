package com.akash.agni.coach

import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PainRulesTest {
    private val knee = PainLimits(
        setOf("goblet_squat", "leg_press", "split_squat", "trx_split_squat", "leg_curl", "bike_warmup", "treadmill_warmup",
            "bike_intervals", "elliptical_intervals", "stair_climber", "incline_walk", "long_walk"),
        listOf("glute_bridge", "lat_pulldown", "machine_chest_press", "chest_supported_row", "dead_bug"),
    )

    private fun advise(day: Int, limits: PainLimits) = DayAdvice.advise(
        AdviceInput(MON.plusDays(day.toLong()), Plan.forDay(MON.plusDays(day.toLong()).dayOfWeek), emptyList(), LA,
            painAreas = setOf("knee"), painLimits = limits),
    )

    @Test fun legDayLosesEveryMoveThatLoadsTheKnee() {
        val a = advise(0, knee)
        assertEquals(AdviceKind.PAIN, a.kind)
        val w = a.workout!!
        val ids = w.blocks.map { it.exerciseId }
        assertTrue(ids.toString(), ids.none { it in knee.avoid })
        assertTrue(w.blocks.flatMap { it.swaps }.none { it in knee.avoid })
        assertTrue("glute_bridge" in ids)
        assertEquals("no move twice", ids.size, ids.toSet().size)
        assertEquals("Your knee hurts. Moves that load it are left out.", a.reason)
        assertEquals("lower_core", a.planValue)
    }

    @Test fun aWalkDayWithABadKneeIsRest() {
        val a = advise(1, knee)
        assertNull(a.workout)
        assertEquals(Plan.REST, a.planValue)
        assertEquals(AdviceKind.PAIN, a.kind)
    }

    @Test fun aDayWithNothingLeftBecomesAWalkIfWalkingIsAllowed() {
        val strength = Plan.lowerCore.blocks.filter { it.kind != Kind.CARDIO }.flatMap { listOf(it.exerciseId) + it.swaps }
        val a = advise(0, PainLimits(strength.toSet() + "incline_walk", emptyList()))
        assertEquals("long_walk", a.workout!!.id)
        assertEquals("long_walk", a.planValue)
    }

    @Test fun aWeekOfPainSaysSeeADoctor() {
        val a = advise(0, knee.copy(old = setOf("knee")))
        assertEquals("Your knee has hurt for a week or more. See a doctor.", a.reason)
        val untouched = advise(0, PainLimits(emptySet(), emptyList(), old = setOf("knee")))
        assertNotNull(untouched.workout)
        assertTrue(untouched.reason.startsWith("Your knee has hurt"))
    }

    @Test fun nothingToAvoidLeavesTheWorkoutAlone() {
        assertEquals(Plan.lowerCore, PainRules.fit(Plan.lowerCore, PainLimits(setOf("db_bench"), emptyList())))
    }
}

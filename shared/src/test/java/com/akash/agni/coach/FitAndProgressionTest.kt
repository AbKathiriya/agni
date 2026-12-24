package com.akash.agni.coach

import com.akash.agni.data.Block
import com.akash.agni.data.DayKind
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FitAndProgressionTest {
    private fun reps(w: Workout) = w.blocks.filter { it.kind == Kind.REPS }

    @Test fun twentyMinutesIsAShortWarmupAndThreeMoves() {
        val w = FitWorkout.fit(Plan.lowerCore, 20)
        assertEquals(180, w.blocks.first().seconds)
        assertEquals(listOf("goblet_squat", "db_rdl", "split_squat"), w.blocks.drop(1).map { it.exerciseId })
        assertEquals(listOf(2, 2, 2), reps(w).map { it.sets })
        assertEquals("Legs, ${w.minutes} min", w.title)
    }

    @Test fun thirtyHasFewerSetsAndAShorterFinisher() {
        val w = FitWorkout.fit(Plan.upperConditioning, 30)
        assertTrue(reps(w).all { it.sets <= 2 })
        assertTrue(w.blocks.filter { it.exerciseId == "bike_intervals" }.all { it.seconds < 600 && it.intervals != null })
    }

    @Test fun energyChangesSetsNotTheOrder() {
        val tired = FitWorkout.fit(Plan.lowerCore, 45, Energy.TIRED)
        assertEquals(listOf(2, 2, 2, 2, 2), reps(tired).map { it.sets })
        val one = Plan.lowerCore.copy(blocks = listOf(Block("goblet_squat", sets = 1, repsMin = 10)))
        assertEquals(1, FitWorkout.fit(one, 45, Energy.TIRED).blocks.single().sets)
        val strong = FitWorkout.fit(Plan.fullBody, 45, Energy.STRONG)
        assertEquals(listOf(4, 4), reps(strong).take(2).map { it.sets })
        assertEquals(Plan.fullBody.blocks.map { it.exerciseId }.filter { id -> strong.blocks.any { it.exerciseId == id } },
            strong.blocks.map { it.exerciseId })
    }

    @Test fun alwaysFits() {
        val r = Random(3)
        fun random() = Workout("x", "x", 45, 10, List(r.nextInt(1, 10)) {
            if (r.nextInt(4) == 0) Block("stair_climber", Kind.CARDIO, sets = 1, seconds = r.nextInt(60, 2000))
            else Block("db_row", sets = r.nextInt(1, 6), repsMin = r.nextInt(1, 25), perSide = r.nextBoolean(), restSec = r.nextInt(200))
        }, dayKind = DayKind.FULL)
        for (w in Plan.all + List(1000) { random() }) for (m in listOf(20, 30, 45)) for (e in Energy.entries) {
            val out = FitWorkout.fit(w, m, e)
            assertTrue("${w.id} $m $e ${FitWorkout.seconds(out)}", FitWorkout.seconds(out) <= m * 60)
        }
    }

    @Test fun planWorkoutsKeepTheirBigMovesInTwentyMinutes() {
        for (w in Plan.all.filter { it.isStrength }) for (e in Energy.entries) {
            assertEquals(3, reps(FitWorkout.fit(w, 20, e)).size)
        }
    }

    @Test fun weeks() {
        assertEquals(1, Progression.week(MON, MON.plusDays(6)))
        assertEquals(2, Progression.week(MON, MON.plusDays(7)))
        assertEquals(listOf(30, 30, 35, 35, 40, 40, 40), (1..7).map { Progression.walkMinutes(it) })
        fun sets(week: Int) = reps(Progression.apply(Plan.lowerCore, week).workout).map { it.sets }
        assertEquals(listOf(2, 2, 2, 2, 2), sets(2))
        assertEquals(listOf(3, 3, 3, 2, 2), sets(3))
        assertEquals(listOf(2, 2, 2, 1, 1), sets(7))
        assertEquals(listOf(3, 3, 3, 2, 2), sets(14 - 1))
    }

    @Test fun secondBlockLowersTheBigMovesAndTheThirdGoesBack() {
        fun goblet(week: Int) = Progression.apply(Plan.lowerCore, week).workout.blocks[1]
        assertEquals(10 to 15, goblet(6).repsMin to goblet(6).repsMax)
        assertEquals(8 to 13, goblet(8).repsMin to goblet(8).repsMax)
        assertEquals(10 to 15, goblet(15).repsMin to goblet(15).repsMax)
        assertEquals(-2, Progression.repShift(8, Plan.lowerCore, "goblet_squat"))
        assertEquals(0, Progression.repShift(8, Plan.lowerCore, "leg_curl"))
        assertTrue(Progression.apply(Plan.lowerCore, 8).changes.all { it.count { c -> c == '.' } == 1 })
    }

    @Test fun welcomeBack() {
        val fri = done(MON.minusDays(3), Plan.fullBody)
        // Monday done as planned, Wednesday next: nothing to come back from.
        assertEquals(null, WelcomeBack.check(MON.plusDays(2), listOf(fri, done(MON, Plan.lowerCore), done(MON.plusDays(1), Plan.inclineWalk)), null))
        assertEquals(25, WelcomeBack.check(MON.plusDays(1), listOf(fri), null)!!.xp)
        assertEquals(null, WelcomeBack.check(MON.plusDays(1), listOf(fri), MON.minusDays(2)))
        assertEquals(null, WelcomeBack.check(MON, emptyList(), null))
        // Three days with nothing, even without a strength day in between.
        val thu = done(MON.minusDays(4), Plan.inclineWalk)
        assertTrue(WelcomeBack.check(MON, listOf(thu), null) { null } != null)
        assertEquals(null, WelcomeBack.check(MON.minusDays(1), listOf(thu), null) { null })
    }
}

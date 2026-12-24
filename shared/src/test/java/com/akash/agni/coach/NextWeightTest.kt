package com.akash.agni.coach

import com.akash.agni.data.Block
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class NextWeightTest {
    private val goblet = Block("goblet_squat", sets = 3, repsMin = 10, repsMax = 15)
    private val curl = Block("leg_curl", sets = 2, repsMin = 12, repsMax = 15)
    private val bug = Block("dead_bug", sets = 2, repsMin = 8)

    private fun day(n: Long, weight: Double, vararg reps: Int, rir: Int? = 2, id: String = "goblet_squat") =
        NextWeight.Day(MON.plusDays(n), reps.mapIndexed { i, r -> SetDone(id, i + 1, r, lb(weight), rir = rir) })

    private fun next(vararg d: NextWeight.Day, block: Block = goblet) = NextWeight.next(d.toList(), block, WeightUnit.LB)
    private fun pounds(n: NextWeight.Next) = Math.round(WeightUnit.LB.fromKg(n.weightKg) * 10) / 10.0

    @Test fun lightDumbbellsNeedTwentyReps() {
        val n = next(day(0, 20.0, 14, 13, 12))
        assertEquals(20.0, pounds(n), 0.0)
        assertEquals(20, n.goalReps)
        assertEquals(listOf(14, 13, 12), n.reps)
        assertEquals("You did 14, 13, 12. Aim for 20 before you go up to 25 lb.", n.reason)
        val up = next(day(0, 20.0, 20, 20, 20))
        assertEquals(25.0, pounds(up), 0.0)
        assertEquals(listOf(10), up.reps)
    }

    @Test fun anEasyDayNeverAsksForMore() {
        val bodyweight = NextWeight.next(listOf(day(0, 0.0, 9, 8, id = "dead_bug")), bug, WeightUnit.LB, ease = Ease.HOLD)
        assertEquals("Lighter day. The same reps as last time.", bodyweight.reason)
        assertTrue(bodyweight.easy && !bodyweight.building)
        val held = NextWeight.next(listOf(day(0, 20.0, 20, 20, 20)), goblet, WeightUnit.LB, ease = Ease.HOLD)
        assertEquals(20.0, pounds(held), 0.0)
        assertTrue(held.easy)
        assertTrue(!next(day(0, 20.0, 14, 13, 12)).easy)
    }

    @Test fun theGoalDependsOnTheWeight() {
        assertEquals(listOf(20, 15, 15, 12, 12), listOf(20.0, 25.0, 30.0, 35.0, 50.0).map { NextWeight.dumbbellGoal(lb(it)) })
        assertEquals(20, NextWeight.dumbbellGoal(9.0))
        assertEquals(12, NextWeight.dumbbellGoal(17.5))
    }

    /** You lift yourself too, so 5 lb is a small step and ten reps on each side are enough. */
    @Test fun splitSquatsGoUpAtTheTopOfTheirRange() {
        val split = Block("split_squat", sets = 3, repsMin = 8, repsMax = 10, perSide = true)
        val n = next(day(0, 10.0, 10, 10, 10, id = "split_squat"), block = split)
        assertEquals(15.0, pounds(n), 0.0)
        assertEquals(10.0, pounds(next(day(0, 10.0, 10, 9, 9, id = "split_squat"), block = split)), 0.0)
    }

    @Test fun allSetsAreNeeded() {
        assertEquals(NextWeight.Step.SAME, next(day(0, 25.0, 15, 15)).step)
        assertEquals(NextWeight.Step.UP, next(day(0, 25.0, 15, 15, 15)).step)
    }

    @Test fun warmupSetNeverCounts() {
        val d = day(0, 25.0, 15, 15, 15)
        val warm = d.copy(sets = listOf(SetDone("goblet_squat", 0, 3, lb(10.0))) + d.sets)
        assertEquals(NextWeight.Step.UP, next(warm).step)
    }

    @Test fun machinesGoUpAtTheTopWithSomethingLeft() {
        val n = next(day(0, 50.0, 15, 15, rir = 1, id = "leg_curl"), block = curl)
        assertEquals(55.0, pounds(n), 0.0)
        assertEquals(50.0, pounds(next(day(0, 50.0, 15, 15, rir = 0, id = "leg_curl"), block = curl)), 0.0)
    }

    @Test fun downAfterTwoShortSessionsOrAnEmptyFirstSet() {
        assertEquals(NextWeight.Step.SAME, next(day(0, 30.0, 10, 9, 8)).step)
        val twice = next(day(0, 30.0, 10, 9, 8), day(7, 30.0, 10, 10, 9))
        assertEquals(25.0, pounds(twice), 0.0)
        assertEquals(listOf(10), twice.reps)
        assertEquals(NextWeight.Step.DOWN, next(day(0, 30.0, 8, 8, 8, rir = 0)).step)
    }

    @Test fun fiftyPoundsIsTheEnd() {
        val n = next(day(0, 50.0, 12, 12, 12))
        assertEquals(50.0, pounds(n), 0.0)
        assertEquals("split_squat", n.swapTo)
        assertTrue("leg press" in n.reason)
    }

    @Test fun bodyWeightNeverGetsWeight() {
        val d = NextWeight.Day(MON, listOf(SetDone("dead_bug", 1, 8), SetDone("dead_bug", 2, 8)))
        val n = next(d, block = bug)
        assertEquals(0.0, n.weightKg, 0.0)
        assertEquals(listOf(8, 8), n.reps)
        val push = next(NextWeight.Day(MON, (1..3).map { SetDone("incline_pushup", it, 12) }),
            block = Plan.fullBody.blocks.first { it.exerciseId == "incline_pushup" })
        assertEquals("knee_pushup", push.swapTo)
    }

    @Test fun heavyBlockAndEasyWeek() {
        val h = listOf(day(0, 25.0, 13, 13, 13))
        assertEquals(NextWeight.Step.UP, NextWeight.next(h, goblet.copy(repsMin = 8, repsMax = 13), WeightUnit.LB, repShift = -2).step)
        val held = NextWeight.next(listOf(day(0, 25.0, 15, 15, 15)), goblet, WeightUnit.LB, hold = true)
        assertEquals(25.0, pounds(held), 0.0)
    }

    @Test fun afterASet() {
        val heavy = NextWeight.afterSet(SetDone("goblet_squat", 1, 6, lb(35.0), rir = 0), goblet, WeightUnit.LB)
        assertEquals(30.0, pounds(heavy), 0.0)
        val fine = NextWeight.afterSet(SetDone("goblet_squat", 1, 20, lb(20.0), rir = 4), goblet, WeightUnit.LB)
        assertEquals(20.0, pounds(fine), 0.0)
        assertEquals(listOf(20), fine.reps)
    }

    @Test fun neverMoreThanOneStep() {
        val r = Random(5)
        val blocks = listOf(goblet, curl, bug, Block("db_bench", sets = 2, repsMin = 6, repsMax = 8))
        repeat(5000) {
            val unit = WeightUnit.entries[r.nextInt(2)]
            val block = blocks[r.nextInt(blocks.size)]
            val dumbbell = block.exercise.load == com.akash.agni.data.Load.DUMBBELL
            val top = if (unit == WeightUnit.LB) 10 else 9 // 50 lb, or 22.5 kg
            val history = List(r.nextInt(0, 5)) { d ->
                val w = unit.toKg(r.nextInt(0, top + 1) * unit.step)
                NextWeight.Day(MON.plusDays(d.toLong()), List(r.nextInt(1, 5)) { i ->
                    SetDone(block.exerciseId, r.nextInt(0, 2) * i + i, r.nextInt(0, 30), w,
                        rir = if (r.nextBoolean()) r.nextInt(5) else null)
                })
            }
            val n = NextWeight.next(history, block, unit, if (r.nextBoolean()) -2 else 0)
            val last = history.lastOrNull { d -> d.sets.any { it.isReal && it.reps > 0 } }
                ?.sets?.last { it.isReal && it.reps > 0 }?.weightKg ?: 0.0
            assertTrue(n.weightKg >= 0)
            if (last == 0.0 || block.exercise.load == com.akash.agni.data.Load.BODY) assertEquals(0.0, n.weightKg, 0.0)
            else assertTrue("$history $n", abs(unit.fromKg(n.weightKg) - unit.fromKg(last)) <= unit.step + 1e-6)
            if (dumbbell) assertTrue(WeightUnit.LB.fromKg(n.weightKg) <= 50.0 + 1e-6)
        }
    }
}

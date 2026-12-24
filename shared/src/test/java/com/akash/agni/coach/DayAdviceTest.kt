package com.akash.agni.coach

import com.akash.agni.data.Kind
import com.akash.agni.data.Muscle
import com.akash.agni.data.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import kotlin.random.Random

class DayAdviceTest {
    private val wed = MON.plusDays(2)
    private val lastFri = MON.minusDays(3)
    private val usualHistory = listOf(done(lastFri, Plan.fullBody), done(MON, Plan.lowerCore))

    private fun input(
        date: java.time.LocalDate = wed, sessions: List<PastSession> = usualHistory, sleep: Double? = null,
        energy: Energy? = null, pain: Set<String> = emptySet(), sick: Boolean = false, minutes: Int? = null, week: Int = 3,
    ) = AdviceInput(date, Plan.forDay(date.dayOfWeek), sessions, LA, sleepHours = sleep, energy = energy,
        painAreas = pain, sick = sick, minutesAvailable = minutes, planWeek = week)

    private fun advise(i: AdviceInput) = DayAdvice.advise(i)
    private fun sets(a: Advice) = a.workout!!.blocks.filter { it.kind == Kind.REPS }.map { it.sets }

    @Test fun plannedWorkoutWithItsFacts() {
        val a = advise(input(sleep = 7.0))
        assertEquals(AdviceKind.PLANNED, a.kind)
        assertEquals(Plan.upperConditioning, a.workout)
        assertEquals("Upper body last worked on Friday. You slept 7 hours.", a.reason)
    }

    @Test fun painAndSicknessComeFirst() {
        val a = advise(input(pain = setOf("knee"), sleep = 4.0))
        assertEquals(AdviceKind.PAIN, a.kind)
        assertNull(a.workout)
        assertEquals(Plan.REST, a.planValue)
        assertTrue("knee" in a.reason)
        assertEquals(AdviceKind.PAIN, advise(input(sick = true)).kind)
    }

    @Test fun underFiveHoursIsAnEasyWalk() {
        val a = advise(input(sleep = 4.5, energy = Energy.STRONG))
        assertEquals(AdviceKind.SHORT_SLEEP, a.kind)
        assertEquals(Plan.inclineWalk.id, a.workout!!.id)
        assertTrue(a.workout!!.minutes in 20..30)
        assertEquals("Just walk.", a.headline)
        assertEquals(AdviceKind.PLANNED, advise(input(sleep = 6.0)).kind)
        assertEquals(AdviceKind.EASIER, advise(input(sleep = 5.0)).kind)
    }

    @Test fun legsTwoDaysRunningBecomesUpperBody() {
        val a = advise(AdviceInput(MON.plusDays(1), Plan.lowerCore, usualHistory, LA))
        assertEquals(AdviceKind.OTHER_MUSCLES, a.kind)
        assertEquals(Plan.upperConditioning.id, a.workout!!.id)
        assertEquals("Thighs, hamstrings and glutes worked yesterday. Train the rest today.", a.reason)
    }

    @Test fun whenEverythingIsTiredItIsAWalk() {
        val a = advise(AdviceInput(MON.plusDays(1), Plan.lowerCore, listOf(done(MON, Plan.fullBody)), LA))
        assertEquals(AdviceKind.OTHER_MUSCLES, a.kind)
        assertEquals(Plan.inclineWalk.id, a.workout!!.id)
    }

    @Test fun coreDoesNotCountAndOneSetDoesNot() {
        val core = done(MON, Plan.lowerCore).copy(sets = listOf(SetDone("dead_bug", 1, 8), SetDone("dead_bug", 2, 8),
            SetDone("goblet_squat", 0, 10), SetDone("goblet_squat", 1, 10)))
        assertEquals(emptySet<Muscle>(), workedMuscles(listOf(core)))
    }

    @Test fun setsDecideNotTheTitle() {
        // Titled "legs" but he only did pulldowns, so legs are still free.
        val odd = done(MON, Plan.lowerCore).copy(sets = (1..3).map { SetDone("lat_pulldown", it, 12) })
        val a = advise(AdviceInput(MON.plusDays(1), Plan.lowerCore, listOf(odd), LA))
        assertEquals(AdviceKind.PLANNED, a.kind)
    }

    @Test fun fridayAfterWednesdayEveningIsAllowed() {
        val a = advise(input(MON.plusDays(4), listOf(done(MON, Plan.lowerCore), done(wed, Plan.upperConditioning, 19, 0))))
        assertEquals(AdviceKind.PLANNED, a.kind)
    }

    @Test fun tenDaysWithoutStrengthIsLighter() {
        val a = advise(input(MON, listOf(done(MON.minusDays(10), Plan.fullBody)), sleep = 5.5))
        assertEquals(AdviceKind.COMEBACK, a.kind)
        assertEquals(listOf(2, 2, 2, 2, 2), sets(a))
        assertEquals("Your last strength workout was 10 days ago.", a.reason)
        assertEquals(AdviceKind.EASIER, advise(input(MON, listOf(done(MON.minusDays(9), Plan.fullBody)), sleep = 5.5)).kind)
    }

    @Test fun noHistoryIsNotALongBreak() {
        val a = advise(input(MON, emptyList()))
        assertEquals(AdviceKind.PLANNED, a.kind)
        assertNull(a.missed)
    }

    @Test fun tiredMeansOneSetLess() {
        val a = advise(input(energy = Energy.TIRED))
        assertEquals(AdviceKind.EASIER, a.kind)
        assertEquals(listOf(2, 2, 2, 2, 2), sets(a))
        assertTrue("One set less." in a.changes)
        // Already two sets in week 1: nothing to take away, so nothing is claimed.
        assertTrue("One set less." !in advise(input(energy = Energy.TIRED, week = 1)).changes)
    }

    @Test fun littleTimeGivesThreeBigMoves() {
        val a = advise(input(minutes = 20))
        assertEquals(AdviceKind.SHORT_TIME, a.kind)
        assertEquals(listOf("lat_pulldown", "db_bench", "chest_supported_row"), a.workout!!.blocks.drop(1).map { it.exerciseId })
        assertTrue(a.workout!!.minutes <= 20)
    }

    @Test fun missedMondayComesBackOnTuesday() {
        val a = advise(input(MON.plusDays(1), listOf(done(lastFri, Plan.fullBody))))
        assertEquals(AdviceKind.MISSED, a.kind)
        assertEquals(Plan.lowerCore.id, a.planValue)
        assertEquals("Monday's workout is still open.", a.reason)
        assertEquals(MON, a.missed)
    }

    @Test fun aMissedDayDoneLaterIsNotOpen() {
        val a = advise(input(wed, listOf(done(lastFri, Plan.fullBody), done(MON.plusDays(1), Plan.lowerCore))))
        assertNull(a.missed)
    }

    @Test fun restDayStaysRestAndDoneStaysDone() {
        assertEquals(AdviceKind.REST_DAY, advise(input(MON.plusDays(6))).kind)
        val a = advise(input(wed, usualHistory + done(wed, Plan.upperConditioning, 7, 0)))
        assertEquals(AdviceKind.DONE, a.kind)
        assertNull(a.workout)
    }

    @Test fun weekOneHasTwoSets() {
        assertEquals(listOf(2, 2, 2, 2, 2), sets(advise(input(week = 1))))
    }

    @Test fun randomDaysNeverTrainTiredMuscles() {
        val r = Random(7)
        repeat(3000) {
            val date = MON.plusDays(r.nextInt(400).toLong())
            val history = randomHistory(r, date, 14)
            val atTime = LocalTime.of(r.nextInt(6, 22), 0)
            val i = AdviceInput(
                date, Plan.all.getOrNull(r.nextInt(Plan.all.size + 1)), history, LA, atTime,
                sleepHours = if (r.nextBoolean()) r.nextInt(3, 10).toDouble() else null,
                energy = Energy.entries.getOrNull(r.nextInt(4)),
                painAreas = if (r.nextInt(20) == 0) setOf("back") else emptySet(),
                minutesAvailable = if (r.nextInt(3) == 0) r.nextInt(10, 60) else null,
                planWeek = r.nextInt(1, 30),
            )
            val a = DayAdvice.advise(i)
            assertTrue(a.headline.split(" ").size in 2..3)
            assertTrue(a.reason.isNotBlank())
            val w = a.workout ?: return@repeat
            assertTrue(w.blocks.isNotEmpty())
            val max = i.minutesAvailable
            if (max != null) assertTrue("${w.title} > $max", w.minutes <= max)
            if (w.isStrength) {
                val tired = DayAdvice.tiredMuscles(history, date, atTime, LA)
                assertTrue("$a $tired", w.restingMuscles.none { it in tired })
            }
        }
    }
}

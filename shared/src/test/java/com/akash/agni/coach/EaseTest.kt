package com.akash.agni.coach

import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lighter days and comebacks, imported walks and activities. */
class EaseTest {
    private val curl = Plan.lowerCore.blocks.first { it.exerciseId == "leg_curl" }
    private val history = listOf(
        NextWeight.Day(MON.minusDays(14), (1..curl.sets).map { SetDone("leg_curl", it, curl.repsMax, lb(50.0), rir = 2) }),
    )

    private fun next(ease: Ease) = NextWeight.next(history, curl, WeightUnit.LB, ease = ease)

    @Test fun theWeightFollowsTheDay() {
        assertEquals(lb(55.0), next(Ease.NORMAL).weightKg, 1e-9)
        assertEquals(lb(50.0), next(Ease.HOLD).weightKg, 1e-9)
        val back = next(Ease.STEP_DOWN)
        assertEquals(lb(45.0), back.weightKg, 1e-9)
        assertTrue(back.reason, "lighter" in back.reason)
    }

    private fun input(sessions: List<PastSession>, sleep: Double? = null, lastStrength: java.time.LocalDate? = null) =
        AdviceInput(MON, Plan.lowerCore, sessions, LA, LocalTime.of(18, 0), sleepHours = sleep, lastStrength = lastStrength)

    @Test fun theAdviceSaysHowHeavy() {
        val lately = listOf(done(MON.minusDays(4), Plan.fullBody))
        assertEquals(Ease.NORMAL, DayAdvice.advise(input(lately)).ease)
        assertEquals(Ease.HOLD, DayAdvice.advise(input(lately, sleep = 5.5)).ease)
        assertEquals(Ease.HOLD, DayAdvice.advise(input(lately, sleep = 4.0)).ease)
        assertEquals(Ease.STEP_DOWN, DayAdvice.advise(input(listOf(done(MON.minusDays(14), Plan.fullBody)))).ease)
    }

    @Test fun aBreakLongerThanTheHistoryIsStillAComeback() {
        val advice = DayAdvice.advise(input(emptyList(), lastStrength = MON.minusDays(70)))
        assertEquals(AdviceKind.COMEBACK, advice.kind)
        assertEquals(Ease.STEP_DOWN, advice.ease)
    }

    @Test fun importedWalksDoNotTeachTheGymTime() {
        val walks = (1L..3L).map {
            done(MON.minusWeeks(it), Plan.inclineWalk, 7, 0).copy(kind = SessionKind.CARDIO, imported = true)
        }
        assertEquals(UsualTime.Source.CHOSEN, UsualTime.learn(MON, walks, LA).source)
        val lifting = walks.map { it.copy(kind = SessionKind.STRENGTH) }
        assertEquals(LocalTime.of(7, 0), UsualTime.learn(MON, lifting, LA).time)
    }

    @Test fun theShortVersionKeepsAnActivitysName() {
        val play = Plan.fromValue("activity:Cricket")!!
        assertEquals("Cricket", FitWorkout.fit(play, 20).title)
    }
}

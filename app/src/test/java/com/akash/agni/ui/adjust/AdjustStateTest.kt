package com.akash.agni.ui.adjust

import com.akash.agni.coach.Advice
import com.akash.agni.coach.AdviceKind
import com.akash.agni.coach.Energy
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.ui.today.TodaySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdjustStateTest {
    private fun advice(w: Workout?, kind: AdviceKind, reason: String = "Why.", changes: List<String> = emptyList()) =
        Advice(w, Plan.valueOf(w), kind, "Rest well.", reason, changes)

    private fun ui(a: Advice, energy: Energy = Energy.OKAY) = adjustUi(DayKind.LEGS, 45, energy, a)

    @Test fun `the preview lists every move with its sets and reps`() {
        val ui = ui(advice(Plan.lowerCore, AdviceKind.PLANNED))
        assertEquals("7 moves. Big ones first.", ui.heading)
        assertEquals(Move("Easy bike warm-up", "5 min"), ui.moves.first())
        assertEquals("3 × 10–15", ui.moves[1].amount)
        assertEquals("3 × 8–10 each side", ui.moves[3].amount)
        assertEquals("3 × 30 s", ui.moves.last().amount)
        assertEquals("Start, 40 min", ui.button)
        assertNull(ui.note)
    }

    @Test fun `the reason shows only when the coach changes more than you asked`() {
        assertNull(ui(advice(Plan.lowerCore, AdviceKind.SHORT_TIME)).note)
        assertNull(ui(advice(Plan.lowerCore, AdviceKind.EASIER), Energy.TIRED).note)
        assertEquals("Why.", ui(advice(Plan.lowerCore, AdviceKind.EASIER)).note)
        assertEquals(
            "Why. Upper instead of legs.",
            ui(advice(Plan.upperConditioning, AdviceKind.OTHER_MUSCLES, changes = listOf("Upper instead of legs."))).note,
        )
    }

    @Test fun `a day with no workout has nothing to start`() {
        val ui = ui(advice(null, AdviceKind.REST_DAY))
        assertEquals(AdjustAction.NONE, ui.action)
        assertEquals("Rest well.", ui.heading)
        assertEquals("Why.", ui.note)
    }

    @Test fun `a sport day logs instead of starting`() {
        val ui = ui(advice(Plan.activity, AdviceKind.PLANNED))
        assertEquals(AdjustAction.LOG, ui.action)
        assertEquals("Log activity", ui.button)
    }

    @Test fun `the screen opens on what Today shows`() {
        assertEquals(45 to Energy.OKAY, startChoice(TodaySample.plan()))
        assertEquals(30 to Energy.TIRED, startChoice(TodaySample.plan(workout = Plan.inclineWalk, kind = AdviceKind.EASIER)))
    }
}

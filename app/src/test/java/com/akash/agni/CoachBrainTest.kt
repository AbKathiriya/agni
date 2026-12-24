package com.akash.agni

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.coach.AdviceKind
import com.akash.agni.coach.Energy
import com.akash.agni.data.DayKind
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.Plan
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.Today
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class CoachBrainTest {
    @get:Rule val t = TestDb()

    private fun brain() = CoachBrain(t.db, t.settings, Today { t.today }, clock = { LocalTime.of(12, 0) })
    private fun plan() = runBlocking { brain().plan.first() }

    /** Today is leg day whatever weekday the test runs on, and the plan is in its third week (no beginner cut). */
    @Before fun legDay() = runBlocking {
        Schedule(t.settings).set(t.today, Plan.lowerCore)
        // The days before are walks, so that the week's own strength days never count as missed.
        for (n in 1L..3L) Schedule(t.settings).set(t.today.minusDays(n), Plan.inclineWalk)
        t.settings.importRaw(t.settings.exportRaw() + ("plan_start_day" to t.daysAgo(14)))
        // A recent workout for other muscles, so that no rule for a long break applies.
        val id = t.add(session(t.daysAgo(3), "upper_cond"))
        t.add(setLog("lat_pulldown", t.daysAgo(3), 12, 30.0, 1, id), setLog("lat_pulldown", t.daysAgo(3), 12, 30.0, 2, id))
    }

    @Test fun aNormalDayGivesTheWorkoutOfTheDay() {
        val p = plan()
        assertEquals("lower_core", p.advice.workout?.id)
        assertEquals(DayKind.LEGS, p.kind)
        assertFalse(p.doneToday)
        assertEquals(3, p.week)
    }

    @Test fun aVeryShortNightFromTheJournalGivesAWalk() {
        runBlocking { t.db.journal().upsert(JournalEntry(t.today.toEpochDay(), "", 0, 4.5)) }
        val p = plan()
        assertEquals(AdviceKind.SHORT_SLEEP, p.advice.kind)
        assertEquals(DayKind.WALK, p.kind)
    }

    @Test fun adjustChangesThePlanForTodayAndPreviewDoesNot() = runBlocking {
        val b = brain()
        val short = b.preview(20, Energy.OKAY).workout!!
        assertTrue(short.blocks.size < Plan.lowerCore.blocks.size)
        assertEquals(Plan.lowerCore.blocks.size, b.plan.first().advice.workout!!.blocks.size)
        b.adjust(20, Energy.OKAY)
        assertEquals(short.blocks, b.plan.first().advice.workout!!.blocks)
        assertEquals(short.blocks, b.workoutFor("lower_core")!!.blocks)
    }

    @Test fun aFinishedWorkoutIsDone() {
        t.add(session(t.today.toEpochDay(), "lower_core"))
        val p = plan()
        assertTrue(p.doneToday)
        assertEquals(AdviceKind.DONE, p.advice.kind)
    }
}

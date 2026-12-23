package com.akash.agni.coach

import android.app.Application
import com.akash.agni.TestDb
import com.akash.agni.data.Guide
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.PainLog
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.SessionSaver
import com.akash.agni.domain.Today
import com.akash.agni.domain.prefillFor
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.session
import com.akash.agni.setLog
import com.akash.agni.sync.WearCodec
import com.akash.agni.wear.WearSync
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Pain, the welcome back bonus and what the watch gets, with the real form guide. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PainAndWelcomeTest {

    @get:Rule
    val t = TestDb()

    private val app get() = RuntimeEnvironment.getApplication()
    private val guide by lazy {
        Guide.load { name -> listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name")).first { it.exists() }.inputStream() }
    }
    private fun pain() = PainLog(t.db, Today { t.today })
    private fun brain() = CoachBrain(t.db, t.settings, Today { t.today }, clock = { LocalTime.of(12, 0) }, guide = { guide })
    private fun advice() = runBlocking { brain().plan.first().advice }

    /** Leg day in week 3, with an upper body workout three days ago. */
    @Before
    fun legDay() = runBlocking {
        Schedule(t.settings).set(t.today, Plan.lowerCore)
        // Rest before, so that no missed workout depends on the weekday the test runs on.
        for (d in 1L..3L) Schedule(t.settings).set(t.today.minusDays(d), null)
        t.settings.importRaw(t.settings.exportRaw() + ("plan_start_day" to t.daysAgo(14)))
        val id = t.add(session(t.daysAgo(3), "upper_cond"))
        t.add(setLog("lat_pulldown", t.daysAgo(3), 12, 30.0, 1, id), setLog("lat_pulldown", t.daysAgo(3), 12, 30.0, 2, id))
    }

    @Test
    fun aBadKneeTakesEveryListedMoveOut() {
        runBlocking { pain().report("knee", "goblet_squat") }
        val avoid = guide.pain.first { it.area == "knee" }.avoid.toSet()
        val advice = advice()
        assertEquals(AdviceKind.PAIN, advice.kind)
        val blocks = advice.workout!!.blocks
        assertTrue(blocks.none { it.exerciseId in avoid })
        assertTrue(blocks.flatMap { it.swaps }.none { it in avoid })
        assertTrue(blocks.any { it.exerciseId in guide.pain.first { p -> p.area == "knee" }.instead })
        // Starting another day's workout leaves them out too.
        val other = runBlocking { brain().workoutFor("full_body") }!!
        assertTrue(other.blocks.none { it.exerciseId in avoid })
    }

    @Test
    fun painStaysUntilItIsClearedAndCountsItsDays() = runBlocking {
        t.db.coach().insertPain(com.akash.agni.data.PainReport(day = t.daysAgo(20), area = "knee"))
        pain().report("knee", null)
        assertEquals("one report for each area", 1, pain().active.first().size)
        assertEquals("Your knee has hurt for a week or more. See a doctor.", advice().reason)
        pain().clear("knee")
        assertTrue(pain().areas.first().isEmpty())
        assertEquals("lower_core", advice().workout!!.id)
        assertEquals(Plan.lowerCore.blocks.size, advice().workout!!.blocks.size)
    }

    @Test
    fun welcomeBackPaysOnce() = runBlocking {
        val saver = SessionSaver(t.db, HealthConnectManager(app), t.engine, WelcomeAward(t.db, t.settings))
        t.db.query("DELETE FROM workout_sessions", null).moveToFirst()
        t.add(session(t.daysAgo(10), "lower_core"))
        val start = Instant.ofEpochMilli(System.currentTimeMillis() - 1_800_000)
        val day = start.atZone(ZoneId.systemDefault()).toLocalDate()
        val first = saver.save(Plan.lowerCore, start, start.plusSeconds(1200), emptyList(), completed = true, day = day)
        assertEquals("Good to have you back. +25 XP for showing up.", first.welcome)
        val second = saver.save(Plan.inclineWalk, start.plusSeconds(1300), start.plusSeconds(1500), emptyList(), completed = true, day = day)
        assertNull(second.welcome)
        assertEquals(listOf(day.toEpochDay()), t.db.xp().daysOf(WelcomeAward.TYPE))
    }

    @Test
    fun theWatchGetsTheAdvisedBlocksAndHintsForTheirSwaps() = runBlocking {
        runBlocking { pain().report("knee", null) }
        val wear = WearSync(
            app, t.db, t.settings, t.engine, SessionSaver(t.db, HealthConnectManager(app), t.engine), brain(), { guide },
        )
        val plan = WearCodec.decodePlan(WearCodec.encode(wear.todayPlan()))!!
        val shown = advice().workout!!
        assertEquals("lower_core", plan.planValue)
        assertEquals(shown.blocks, plan.blocks)
        for (b in shown.blocks.filter { it.kind == com.akash.agni.data.Kind.REPS }) {
            (listOf(b.exerciseId) + b.swaps).forEach { assertNotNull(it, plan.hints[it]) }
        }
    }

    @Test
    fun aFirstTimeHintHasTheGuidesStartWeight() = runBlocking {
        val block = Plan.lowerCore.blocks.first { it.exerciseId == "goblet_squat" }
        val start = guide.exercises.getValue("goblet_squat").startLb!!
        val p = prefillFor(t.db, WeightUnit.LB, block, start = start)
        assertEquals(0.0, p.weightKg, 0.0)
        assertTrue(p.hint!!, p.hint!!.startsWith("First time. Try ${start.minLb}"))
        assertTrue(p.hint!!.contains(" lb"))
    }

    @Test
    fun anEasierWeekHoldsTheWeight() = runBlocking {
        val block = Plan.lowerCore.blocks.first { it.exerciseId == "leg_curl" }
        val id = t.add(session(t.daysAgo(7)))
        t.add(setLog("leg_curl", t.daysAgo(7), 15, 30.0, 1, id), setLog("leg_curl", t.daysAgo(7), 15, 30.0, 2, id))
        assertTrue(prefillFor(t.db, WeightUnit.KG, block, week = 6).weightKg > 30.0)
        assertEquals(30.0, prefillFor(t.db, WeightUnit.KG, block, week = 7).weightKg, 1e-9)
    }
}

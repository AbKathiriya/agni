package com.akash.agni

import android.app.Application
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.Meal
import com.akash.agni.data.Plan
import com.akash.agni.domain.Coach
import com.akash.agni.domain.Tip
import com.akash.agni.health.HealthConnectManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** SDK 33: Health Connect is a separate app there, and it isn't installed, so the coach gets no steps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CoachTest {

    @get:Rule
    val t = TestDb()

    private fun settings(target: Int = 2000) = runBlocking {
        t.settings.update { s ->
            s.copy(
                startDay = t.daysAgo(60), targetOverride = target, proteinTarget = 100,
                planOverrides = (0..60).associate { t.daysAgo(it) to Plan.REST },
            )
        }
    }

    private fun tips(): Map<String, Tip> = runBlocking {
        val health = HealthConnectManager(RuntimeEnvironment.getApplication())
        assertNotEquals(HealthConnectManager.Status.AVAILABLE, health.status())
        val snap = t.snapshot()
        Coach(t.db, health).tips(t.settings.settings.first(), snap).also { t.assumeSameDay() }.associateBy { it.id }
    }

    private fun week(kcal: Double, protein: Double = 100.0) =
        (1..7).forEach { t.addFoodDay(t.daysAgo(it), kcal, protein) }

    @Test
    fun withNoDataItAsksForLogsAndAWeighIn() {
        settings()
        val tips = tips()
        assertTrue("log_more" in tips)
        assertTrue("weigh_in" in tips)
        assertTrue("strength" in tips)
        assertFalse("steps" in tips)
        assertFalse("steps_ok" in tips)
    }

    @Test
    fun todayIsNotJudged() {
        settings()
        t.addFoodDay(t.daysAgo(0), 4000.0)
        val tips = tips()
        assertTrue("log_more" in tips)
        assertFalse("kcal_over" in tips)
    }

    @Test
    fun overTarget() {
        settings()
        week(2400.0)
        val tips = tips()
        assertTrue("kcal_over" in tips)
        assertFalse("kcal_ok" in tips)
        assertFalse("log_more" in tips)
    }

    @Test
    fun onTargetWithEnoughProtein() {
        settings()
        week(2000.0)
        val tips = tips()
        assertTrue("kcal_ok" in tips)
        assertTrue("protein_ok" in tips)
        assertFalse("protein_low" in tips)
    }

    @Test
    fun farUnderTargetAndShortOfProtein() {
        settings()
        week(1400.0, protein = 50.0)
        val tips = tips()
        assertTrue("kcal_under" in tips)
        assertTrue("protein_low" in tips)
    }

    @Test
    fun sweetChaiEveryDay() {
        settings()
        week(2000.0)
        (1..7).forEach { t.add(foodLog(t.daysAgo(it), 150.0, Meal.SNACKS, name = "Masala chai", servings = 3.0)) }
        assertTrue("chai" in tips())
    }

    @Test
    fun threeStrengthSessionsAreTheFullPlan() {
        settings()
        listOf("lower_core", "upper_cond", "full_body").forEachIndexed { i, id -> t.add(session(t.daysAgo(i + 1), id)) }
        val tips = tips()
        assertTrue("strength_ok" in tips)
        assertFalse("strength" in tips)
    }

    @Test
    fun walksDoNotCountAsStrength() {
        settings()
        (1..4).forEach { t.add(session(t.daysAgo(it), "incline_walk")) }
        assertTrue("strength" in tips())
    }

    @Test
    fun shortSleep() {
        settings()
        runBlocking { (1..3).forEach { t.db.journal().upsert(JournalEntry(t.daysAgo(it), "tired", sleepHours = 5.0)) } }
        assertTrue("sleep" in tips())
    }

    /** Weekly weigh-ins for [weeks] weeks ending yesterday, changing by [perWeekKg] each week. */
    private fun weighIns(weeks: Int, perWeekKg: Double) =
        (0..weeks).forEach { w -> t.add(measurement(t.daysAgo(1 + 7 * (weeks - w)), weightKg = 80.0 + perWeekKg * w)) }

    @Test
    fun losingTooFast() {
        settings()
        weighIns(6, perWeekKg = -1.2)
        val tips = tips()
        assertTrue("too_fast" in tips)
        assertFalse("weight_ok" in tips)
    }

    @Test
    fun losingAtASteadyPace() {
        settings()
        weighIns(6, perWeekKg = -0.4)
        val tips = tips()
        assertTrue("weight_ok" in tips)
        assertFalse("too_fast" in tips)
    }

    @Test
    fun aFlatMonthOfWeeklyWeighInsIsAPlateau() {
        settings()
        (1..14).forEach { t.addFoodDay(t.daysAgo(it), 2000.0) }
        weighIns(8, perWeekKg = 0.0)
        assertTrue("plateau" in tips())
    }

    @Test
    fun atTheCalorieFloorAPlateauSuggestsStepsNotLessFood() {
        settings(target = 1500)
        (1..14).forEach { t.addFoodDay(t.daysAgo(it), 1500.0) }
        weighIns(8, perWeekKg = 0.0)
        val detail = tips().getValue("plateau").detail
        assertTrue(detail.contains("steps"))
        assertFalse(detail.contains("lower your target"))
    }

    @Test
    fun aboveTheCalorieFloorAPlateauCanAlsoSuggestLessFood() {
        settings(target = 2000)
        (1..14).forEach { t.addFoodDay(t.daysAgo(it), 2000.0) }
        weighIns(3, perWeekKg = 0.0)
        assertTrue(tips().getValue("plateau").detail.contains("lower your target by about 100 kcal"))
    }

    @Test
    fun twoWeighInsAreNotYetATrend() {
        settings()
        weighIns(1, perWeekKg = -2.0)
        val tips = tips()
        assertTrue("weigh_in" in tips)
        assertFalse("too_fast" in tips)
    }
}

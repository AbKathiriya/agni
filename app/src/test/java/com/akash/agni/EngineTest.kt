package com.akash.agni

import android.app.Application
import com.akash.agni.data.GoalType
import com.akash.agni.data.Meal
import com.akash.agni.data.Plan
import com.akash.agni.data.Reward
import com.akash.agni.domain.Snapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Engine reads today's date itself, so every case is built around today. Days are made rest days unless a
 * test is about training, which keeps the result the same on every weekday.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EngineTest {

    @get:Rule
    val t = TestDb()

    /** A target of 2000 kcal, the app started [daysBack] days ago, and every day since then a rest day. */
    private fun start(daysBack: Int, changes: Map<Int, String> = emptyMap()) = runBlocking {
        t.settings.update { s ->
            val rest = (0..daysBack).associate { t.daysAgo(it) to Plan.REST }
            val changed = changes.map { (ago, value) -> t.daysAgo(ago) to value }
            s.copy(startDay = t.daysAgo(daysBack), targetOverride = 2000, planOverrides = rest + changed)
        }
    }

    private fun foodDays(vararg ago: Int) = ago.forEach { t.addFoodDay(t.daysAgo(it)) }

    private fun Snapshot.on(ago: Int) = history.single { it.day == today.minusDays(ago.toLong()) }

    /** Days of this week before today: 0 on a Monday, when the week's bank is empty. */
    private val pastDaysThisWeek get() = t.today.dayOfWeek.value - 1

    private fun xpOn(day: Long) = runBlocking { t.db.xp().forDay(day).first() }
    private fun totalXp() = runBlocking { t.db.xp().total().first() }

    // ---------- Today ----------

    @Test
    fun todayTotalsAreTheSumOfTodaysLogs() {
        start(3)
        t.add(
            foodLog(t.daysAgo(0), 400.0, Meal.BREAKFAST, protein = 20.0, carbs = 50.0, fat = 10.0),
            foodLog(t.daysAgo(0), 600.0, Meal.LUNCH, protein = 30.0, carbs = 70.0, fat = 20.0),
            foodLog(t.daysAgo(1), 900.0),
        )
        val s = t.snapshot()
        assertEquals(1000.0, s.eaten, 1e-9)
        assertEquals(50.0, s.protein, 1e-9)
        assertEquals(120.0, s.carbs, 1e-9)
        assertEquals(30.0, s.fat, 1e-9)
        assertEquals(1000, s.left)
    }

    @Test
    fun theTargetFollowsTheLatestWeighIn() = runBlocking {
        start(20)
        t.settings.update { it.copy(targetOverride = 0, startWeightKg = 95.0) }
        t.add(measurement(t.daysAgo(10), weightKg = 90.0), measurement(t.daysAgo(2), weightKg = 80.0), measurement(t.daysAgo(1), waistIn = 34.0))
        assertEquals(80.0, t.snapshot().currentWeight, 1e-9)
    }

    // ---------- Weekly bank ----------

    @Test
    fun bankAddsTheDaysFromMondayToYesterday() {
        start(10)
        (1..10).forEach { t.addFoodDay(t.daysAgo(it), kcal = 1850.0) }
        t.addFoodDay(t.daysAgo(0), kcal = 1200.0)
        assertEquals(150 * pastDaysThisWeek, t.snapshot().bank)
    }

    @Test
    fun overeatingComesOutOfTheBankAndEmptyDaysCountForNothing() {
        start(10)
        (1..10).forEach { if (it != 2) t.addFoodDay(t.daysAgo(it), kcal = 2300.0) }
        val counted = (1..pastDaysThisWeek).count { it != 2 }
        assertEquals(-300 * counted, t.snapshot().bank)
    }

    @Ignore("Plan item 2.5")
    @Test
    fun oneSmallItemDoesNotBankADay() {
        start(10)
        (1..10).forEach { t.add(foodLog(t.daysAgo(it), 90.0, Meal.SNACKS, name = "Masala chai")) }
        assertEquals(0, t.snapshot().bank)
    }

    @Ignore("Plan item 2.5")
    @Test
    fun oneDayBanksAtMost200() {
        start(10)
        (1..10).forEach { t.addFoodDay(t.daysAgo(it), kcal = 1200.0) }
        assertEquals(200 * pastDaysThisWeek, t.snapshot().bank)
    }

    // ---------- Streak and freezes ----------

    @Test
    fun streakCountsFinishedDaysAndTodayOnceItIsOnTrack() {
        start(5)
        foodDays(5, 4, 3, 2, 1)
        assertEquals(5, t.snapshot().streak)
        foodDays(0)
        assertEquals(6, t.snapshot().streak)
    }

    @Test
    fun anUnfinishedTodayNeverBreaksTheStreak() {
        start(3)
        foodDays(3, 2, 1)
        val empty = t.snapshot()
        assertEquals(3, empty.streak)
        assertEquals(1, empty.freezes)
        assertFalse(empty.on(0).usedFreeze)

        t.addFoodDay(t.daysAgo(0), kcal = 6000.0)
        val over = t.snapshot()
        assertEquals(3, over.streak)
        assertEquals(1, over.freezes)
    }

    @Test
    fun aMissedDayUsesAFreezeAndKeepsTheStreak() {
        start(5)
        foodDays(5, 4, 2, 1)
        val s = t.snapshot()
        assertEquals(4, s.streak)
        assertEquals(0, s.freezes)
        assertTrue(s.on(3).usedFreeze)
    }

    @Test
    fun aSecondMissedDayWithNoFreezeBreaksTheStreak() {
        start(6)
        foodDays(6, 5, 3, 1)
        val s = t.snapshot()
        assertEquals(1, s.streak)
        assertEquals(0, s.freezes)
        assertFalse(s.on(2).onTrack)
        assertFalse(s.on(2).usedFreeze)
    }

    @Test
    fun eatingFarOverTargetMissesTheDay() {
        start(2)
        t.addFoodDay(t.daysAgo(2), kcal = 2600.0)
        foodDays(1)
        val s = t.snapshot()
        assertFalse(s.on(2).onTrack)
        assertTrue(s.on(1).onTrack)
    }

    /** A whole past week (Monday to Sunday), so the treat day is paid from the same week's bank. */
    @Test
    fun aBigDayPaidFromTheWeeksBankStaysOnTrack() {
        val mondayAgo = pastDaysThisWeek + 7
        start(mondayAgo)
        (0..4).forEach { t.addFoodDay(t.daysAgo(mondayAgo - it), kcal = 1800.0) }
        t.addFoodDay(t.daysAgo(mondayAgo - 5), kcal = 2800.0)
        assertTrue(t.snapshot().history.single { it.day.toEpochDay() == t.daysAgo(mondayAgo - 5) }.onTrack)
    }

    @Test
    fun aStrengthDayNeedsItsWorkout() {
        start(3, changes = mapOf(2 to "lower_core"))
        foodDays(3, 2, 1)
        val missed = t.snapshot()
        assertFalse(missed.on(2).onTrack)
        assertTrue(missed.on(2).usedFreeze)

        t.add(session(t.daysAgo(2), completed = false))
        assertFalse(t.snapshot().on(2).onTrack)

        t.add(session(t.daysAgo(2)))
        val done = t.snapshot()
        assertTrue(done.on(2).onTrack)
        assertEquals(3, done.streak)
    }

    @Test
    fun everySeventhDayEarnsAFreeze() {
        start(7)
        foodDays(7, 6, 5, 4, 3, 2, 1)
        val s = t.snapshot()
        assertEquals(7, s.streak)
        assertEquals(2, s.freezes)
    }

    @Test
    fun freezesStopAtThree() {
        start(21)
        (1..21).forEach { foodDays(it) }
        val s = t.snapshot()
        assertEquals(21, s.streak)
        assertEquals(3, s.freezes)
    }

    @Ignore("Plan item 2.5")
    @Test
    fun twoSmallItemsAreNotACompleteDay() {
        start(1)
        t.add(foodLog(t.daysAgo(1), 100.0, Meal.BREAKFAST), foodLog(t.daysAgo(1), 100.0, Meal.SNACKS))
        assertFalse(t.snapshot().on(1).onTrack)
    }

    @Ignore("Plan item 2.5")
    @Test
    fun oneMealIsNotACompleteDay() {
        start(1)
        t.add(foodLog(t.daysAgo(1), 750.0, Meal.LUNCH), foodLog(t.daysAgo(1), 750.0, Meal.LUNCH))
        assertFalse(t.snapshot().on(1).onTrack)
    }

    @Ignore("Plan item 2.4")
    @Test
    fun aNewTargetDoesNotRewriteFinishedDays() = runBlocking {
        start(1)
        foodDays(1)
        val before = t.snapshot()
        assertTrue(before.on(1).onTrack)
        t.engine.syncAwards(before, steps = null, hasJournal = false)

        t.settings.update { it.copy(targetOverride = 1500) }
        assertTrue(t.snapshot().on(1).onTrack)
    }

    // ---------- Rewards and XP ----------

    private fun addReward(type: GoalType, target: Double) =
        runBlocking { t.db.rewards().insert(Reward(title = type.name, goalType = type, target = target, createdDay = 0)) }

    @Test
    fun rewardsTrackWaistWeightStreakAndWorkouts() = runBlocking {
        start(3)
        t.settings.update { it.copy(startWeightKg = 82.0) }
        foodDays(3, 2, 1)
        t.add(measurement(t.daysAgo(3), weightKg = 81.0, waistIn = 36.0), measurement(t.daysAgo(1), weightKg = 79.0, waistIn = 35.0))
        t.add(session(t.daysAgo(2)))
        t.add(session(t.daysAgo(1), completed = false))
        t.add(session(t.daysAgo(1), hidden = true))
        GoalType.entries.forEach { addReward(it, 100.0) }

        val s = t.snapshot()
        val current = s.rewards.associate { it.reward.goalType to it.current }
        assertEquals(1.0, current.getValue(GoalType.WAIST_DOWN_IN), 1e-9)
        assertEquals(3.0, current.getValue(GoalType.WEIGHT_DOWN_KG), 1e-9)
        assertEquals(3.0, current.getValue(GoalType.STREAK_DAYS), 1e-9)
        assertEquals(1.0, current.getValue(GoalType.WORKOUTS), 1e-9)
        assertEquals(1, s.workoutsDone)
    }

    @Test
    fun aReachedRewardUnlocksAndPaysOnce() = runBlocking {
        start(2)
        t.add(session(t.daysAgo(1)))
        addReward(GoalType.WORKOUTS, 1.0)

        t.engine.syncAwards(t.snapshot(), steps = null, hasJournal = false)
        val after = t.snapshot()
        t.engine.syncAwards(after, steps = null, hasJournal = false)

        assertEquals(t.daysAgo(0), after.rewards.single().reward.unlockedDay)
        assertEquals(50, totalXp())
    }

    @Test
    fun dailyAwardsAreGivenOncePerDay() = runBlocking {
        start(0)
        t.add(
            foodLog(t.daysAgo(0), 300.0, Meal.BREAKFAST, protein = 40.0),
            foodLog(t.daysAgo(0), 700.0, Meal.LUNCH, protein = 40.0),
            foodLog(t.daysAgo(0), 700.0, Meal.DINNER, protein = 40.0),
        )
        val snap = t.snapshot()
        repeat(2) { t.engine.syncAwards(snap, steps = 9000, hasJournal = true) }
        val types = xpOn(t.daysAgo(0)).associate { it.type to it.xp }
        assertEquals(10, types["log_food"])
        assertEquals(10, types["protein"])
        assertEquals(10, types["steps"])
        assertEquals(5, types["journal"])
    }

    @Test
    fun anOnTrackYesterdayIsPaid() = runBlocking {
        start(1)
        foodDays(1)
        repeat(2) { t.engine.syncAwards(t.snapshot(), steps = null, hasJournal = false) }
        assertEquals(20, xpOn(t.daysAgo(1)).single { it.type == "on_track" }.xp)
        assertEquals(20, totalXp())
    }

    @Test
    fun aWorkoutIsPaidOncePerDay() = runBlocking {
        t.engine.awardWorkout(t.daysAgo(0), Plan.lowerCore)
        t.engine.awardWorkout(t.daysAgo(0), Plan.fullBody)
        assertEquals(Plan.lowerCore.xp, totalXp())
    }

    private fun streakXp(vararg days: Long) =
        days.flatMap { xpOn(it) }.filter { it.type.startsWith("streak") }.sumOf { it.xp }

    @Test
    fun reachingSevenDaysPaysTheStreakBonus() = runBlocking {
        start(6)
        foodDays(6, 5, 4, 3, 2, 1, 0)
        t.engine.syncAwards(t.snapshot(), steps = null, hasJournal = false)
        assertEquals(50, streakXp(t.daysAgo(0)))
    }

    @Ignore("Plan item 2.3")
    @Test
    fun theStreakBonusIsNotPaidAgainWhileTheStreakStaysAtSeven() = runBlocking {
        start(7)
        foodDays(7, 6, 5, 4, 3, 2, 1)
        val snap = t.snapshot()
        assertEquals(7, snap.streak)
        t.engine.syncAwards(snap, steps = null, hasJournal = false)
        // The next morning nothing is logged yet, so the streak is still 7.
        t.engine.syncAwards(snap.copy(today = snap.today.plusDays(1), todayLogs = emptyList()), steps = null, hasJournal = false)
        val tomorrow = t.daysAgo(0) + 1
        assertEquals(50, streakXp(t.daysAgo(1), t.daysAgo(0), tomorrow))
    }

    @Ignore("Plan item 2.3")
    @Test
    fun xpMissedWhileTheAppWasClosedIsPaidLater() = runBlocking {
        start(3)
        foodDays(3)
        t.engine.syncAwards(t.snapshot(), steps = null, hasJournal = false)
        assertNotNull(xpOn(t.daysAgo(3)).singleOrNull { it.type == "on_track" })
    }

    @Test
    fun nothingIsPaidForAnEmptyStart() = runBlocking {
        start(0)
        val snap = t.snapshot()
        t.engine.syncAwards(snap, steps = null, hasJournal = false)
        assertEquals(0, snap.streak)
        assertNull(xpOn(t.daysAgo(0)).firstOrNull())
    }
}

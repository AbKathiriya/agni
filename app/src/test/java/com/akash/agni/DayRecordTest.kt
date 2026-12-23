package com.akash.agni

import android.app.Application
import com.akash.agni.data.DayRecord
import com.akash.agni.data.Meal
import com.akash.agni.data.Plan
import com.akash.agni.domain.Engine
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate

/** Day records, walk days and the date, with a clock the test sets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DayRecordTest {

    @get:Rule
    val t = TestDb()

    /** A fixed week: Monday 7 December 2026. */
    private val monday = LocalDate.of(2026, 12, 7)
    private var date = monday
    private val clock by lazy { Today { date } }
    private val engine by lazy { Engine(t.db, t.settings, clock) }

    private fun day(i: Int) = monday.plusDays(i.toLong())
    private fun epoch(i: Int) = day(i).toEpochDay()

    /** A target of 2000 kcal, started [startedBefore] days before today. */
    private fun setUp(today: LocalDate, startedBefore: Long) = runBlocking {
        date = today
        t.settings.update { it.copy(startDay = today.toEpochDay() - startedBefore, targetOverride = 2000) }
    }

    private fun snapshot(): Snapshot = runBlocking { engine.snapshot().first() }
    private fun records() = runBlocking { t.db.dayRecords().allOnce() }
    private fun Snapshot.on(d: LocalDate) = history.single { it.day == d }

    @Test
    fun finishedDaysAreRecordedWithTheTargetAndPlanOfThatDay() = runBlocking {
        setUp(day(3), startedBefore = 3)
        t.settings.update { it.copy(planOverrides = mapOf(epoch(1) to "activity:Cricket")) }
        engine.closeDays()

        assertEquals(listOf(epoch(0), epoch(1), epoch(2), epoch(3)), records().map { it.day })
        assertEquals(listOf("lower_core", "activity:Cricket", "upper_cond", "incline_walk"), records().map { it.planValue })

        // A new target changes today, not the finished days.
        t.settings.update { it.copy(targetOverride = 1600) }
        engine.closeDays()
        assertEquals(listOf(2000, 2000, 2000, 1600), records().map { it.target })
    }

    @Test
    fun daysWhileTheAppWasClosedKeepTheLastKnownTarget() = runBlocking {
        setUp(day(0), startedBefore = 0)
        engine.closeDays()
        date = day(3)
        t.settings.update { it.copy(targetOverride = 1600) }
        engine.closeDays()
        assertEquals(listOf(2000, 2000, 2000, 1600), records().map { it.target })
    }

    @Test
    fun aRecordedPlanIsNotReplacedByTheWeeklyPlan() = runBlocking {
        setUp(day(1), startedBefore = 1)
        // Monday was a rest day when it happened; the weekly plan now says legs.
        t.db.dayRecords().put(DayRecord(epoch(0), 2000, Plan.REST))
        t.addFoodDay(epoch(0))
        assertTrue(snapshot().on(day(0)).onTrack)
    }

    @Test
    fun everyWeekdayNeedsWhatItsKindAsks() = runBlocking {
        for (i in 0..6) {
            val d = day(i)
            date = d.plusDays(1)
            t.settings.update { it.copy(startDay = d.toEpochDay(), targetOverride = 2000) }
            t.db.clearAllTables()
            t.addFoodDay(d.toEpochDay())
            val name = d.dayOfWeek.name

            val rest = d.dayOfWeek == DayOfWeek.SUNDAY
            val walk = d.dayOfWeek in setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)
            assertEquals(name, rest, snapshot().on(d).onTrack)

            engine.recordSteps(listOf(d to 9000L))
            assertEquals(name, rest || walk, snapshot().on(d).onTrack)

            t.add(session(d.toEpochDay()))
            assertTrue(name, snapshot().on(d).onTrack)
        }
    }

    @Test
    fun aStepGoalBelowTheMarkDoesNotCount() = runBlocking {
        setUp(day(2), startedBefore = 1)
        t.addFoodDay(epoch(1))
        engine.recordSteps(listOf(day(1) to 7999L))
        assertFalse(snapshot().on(day(1)).onTrack)
    }

    @Test
    fun missedStepXpIsPaidOnlyWhenTheStepsAreKnown() = runBlocking {
        setUp(day(3), startedBefore = 3)
        engine.recordSteps(listOf(day(1) to 9000L))
        engine.syncAwards(snapshot(), steps = null, hasJournal = false)
        val paid = (0..2).flatMap { t.db.xp().forDay(epoch(it)).first() }.filter { it.type == "steps" }
        assertEquals(listOf(epoch(1)), paid.map { it.day })
    }

    @Test
    fun missedFoodAndProteinXpGoesBackTwoWeeksOnly() = runBlocking {
        setUp(day(30), startedBefore = 30)
        t.settings.update { it.copy(planOverrides = mapOf(epoch(16) to Plan.REST)) }
        for (i in listOf(15, 16)) {
            repeat(3) { t.add(foodLog(epoch(i), 500.0, Meal.entries[it], protein = 40.0)) }
        }
        engine.syncAwards(snapshot(), steps = null, hasJournal = false)
        assertEquals(emptyList<String>(), t.db.xp().forDay(epoch(15)).first().map { it.type })
        assertEquals(setOf("log_food", "protein", "on_track"), t.db.xp().forDay(epoch(16)).first().map { it.type }.toSet())
    }

    @Test
    fun aStreakBonusPaidLateByAnOlderVersionIsNotPaidTwice() = runBlocking {
        setUp(day(8), startedBefore = 8)
        t.settings.update { s -> s.copy(planOverrides = (0..8).associate { epoch(it) to Plan.REST }) }
        (0..6).forEach { t.addFoodDay(epoch(it)) }
        t.db.xp().award(com.akash.agni.data.XpEvent(day = epoch(7), type = "streak_7", xp = 50))
        engine.syncAwards(snapshot(), steps = null, hasJournal = false)
        assertEquals(listOf(epoch(7)), t.db.xp().daysOf("streak_7"))
    }

    @Test
    fun theSnapshotMovesToTheNewDayAtMidnight() = runBlocking {
        setUp(day(0), startedBefore = 0)
        t.add(foodLog(epoch(0), 500.0))
        val seen = Channel<Snapshot>(Channel.UNLIMITED)
        val watching = launch(Dispatchers.IO) { engine.snapshot().collect { seen.send(it) } }
        try {
            withTimeout(5_000) {
                assertEquals(500.0, seen.receive().eaten, 1e-9)
                date = day(1)
                clock.now()
                var next = seen.receive()
                while (next.today != day(1)) next = seen.receive()
                assertEquals(0.0, next.eaten, 1e-9)
                assertEquals(Plan.inclineWalk, next.todaysWorkout)
            }
        } finally {
            watching.cancel()
        }
    }
}

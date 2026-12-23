package com.akash.agni

import android.app.Application
import android.net.Uri
import com.akash.agni.data.Plan
import com.akash.agni.domain.SessionSaver
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WatchSet
import com.akash.agni.sync.WearCodec
import com.akash.agni.wear.WaitingSession
import com.akash.agni.wear.WatchItems
import com.akash.agni.wear.WearSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Saving a workout that came from the watch. SDK 33, so there is no Health Connect. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class WatchImportTest {

    @get:Rule
    val t = TestDb()

    private fun wear(): WearSync {
        val app = RuntimeEnvironment.getApplication()
        val saver = SessionSaver(t.db, HealthConnectManager(app), t.engine)
        return WearSync(app, t.db, t.settings, t.engine, saver)
    }

    private fun import(s: WatchSession) = runBlocking { wear().importSession(s) }

    /** The Data Layer as the phone sees it: which confirmations and deletions happened, in order. */
    private class Items(var confirms: Boolean = true) : WatchItems {
        val log = mutableListOf<String>()
        override suspend fun confirm(startedAt: Long): Boolean {
            if (confirms) log += "confirm $startedAt"
            return confirms
        }
        override suspend fun delete(item: Uri): Boolean {
            log += "delete ${item.lastPathSegment}"
            return true
        }
    }

    private fun waiting(s: WatchSession, json: String = WearCodec.encode(s)) =
        listOf(WaitingSession(Uri.parse("wear://watch/agni/session/${s.startedAt}"), json))

    private fun morning() = watchSession("lower_core", millisAt(day, 10), millisAt(day, 10, 45))

    private val day get() = t.daysAgo(1)

    private fun watchSession(plan: String, start: Long, end: Long) = WatchSession(
        planValue = plan, startedAt = start, endedAt = end, avgHr = 120, maxHr = 150, kcalTotal = 300.0,
        sets = (1..Plan.lowerCore.blocks.sumOf { it.sets }).map { WatchSet("goblet_squat", it, 10, 10.0, 0) },
    )

    private fun saved() = runBlocking { t.db.workouts().sessionsOnce(day, day) }

    @Test
    fun aWatchWorkoutIsSavedWithItsSetsOnce() = runBlocking {
        val s = watchSession("lower_core", millisAt(day, 10), millisAt(day, 10, 45))
        import(s)
        import(s)
        val only = saved().single()
        assertEquals("lower_core", only.workoutId)
        assertEquals(true, only.completed)
        assertEquals(120, only.avgHr)
        assertEquals(s.sets.size, t.db.workouts().setCount(only.id))
    }

    @Test
    fun aWalkThatOverlapsByAMinuteIsAWorkoutOfItsOwn() {
        t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 45)))
        import(watchSession("incline_walk", millisAt(day, 10, 44), millisAt(day, 11, 15)))
        assertEquals(2, saved().size)
    }

    @Test
    fun aWatchCopyOfAPhoneWorkoutOnlyAddsWhatIsMissing() = runBlocking {
        val id = t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 45), kcal = 250.0))
        val watch = watchSession("lower_core", millisAt(day, 10, 2), millisAt(day, 10, 44))
        t.add(*watch.sets.map { setLog("goblet_squat", day, 12, 20.0, it.setIndex, id) }.toTypedArray())
        import(watch)
        val only = saved().single()
        assertEquals(120, only.avgHr)
        assertEquals(250.0, only.kcal!!, 0.0)
        assertEquals(20.0, t.db.workouts().recentSets("goblet_squat").first().weightKg, 0.0)
    }

    @Test
    fun oneSetOnThePhoneDoesNotHideTheWorkoutOnTheWatch() = runBlocking {
        val id = t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 3), completed = false))
        t.add(setLog("goblet_squat", day, 8, 5.0, 1, id))
        val watch = watchSession("lower_core", millisAt(day, 10, 1), millisAt(day, 10, 44))
        import(watch)
        val only = saved().single()
        assertTrue(only.completed)
        assertEquals(millisAt(day, 10, 44), only.endedAt)
        assertEquals(watch.sets.size, t.db.workouts().realSetCount(only.id))
        assertEquals(60, t.db.xp().total().first())
    }

    @Test
    fun aSavedSessionIsConfirmedAndThenItsItemDeleted() = runBlocking {
        val s = morning()
        val items = Items()
        assertTrue(wear().receive(waiting(s), items))
        assertEquals(listOf("confirm ${s.startedAt}", "delete ${s.startedAt}"), items.log)
        assertEquals(1, saved().size)
    }

    @Test
    fun aFailedSaveKeepsTheItemAndARetrySavesIt() = runBlocking {
        val s = morning()
        val items = Items()
        t.db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER full BEFORE INSERT ON workout_sessions BEGIN SELECT RAISE(ABORT, 'disk full'); END"
        )
        assertFalse(wear().receive(waiting(s), items))
        assertEquals(emptyList<String>(), items.log)
        t.db.openHelper.writableDatabase.execSQL("DROP TRIGGER full")
        assertTrue(wear().receive(waiting(s), items))
        assertEquals(1, saved().size)
    }

    @Test
    fun anUnreadableItemIsKept() = runBlocking {
        val items = Items()
        assertFalse(wear().receive(waiting(morning(), json = "{\"plan\":"), items))
        assertEquals(emptyList<String>(), items.log)
    }

    @Test
    fun aLostConfirmationKeepsTheItemAndASecondDeliverySavesNothingNew() = runBlocking {
        val s = morning()
        val items = Items(confirms = false)
        wear().receive(waiting(s), items)
        assertEquals(emptyList<String>(), items.log)
        items.confirms = true
        wear().receive(waiting(s), items)
        assertEquals(2, items.log.size)
        assertEquals(1, saved().size)
    }

    @Test
    fun aWorkoutDeletedOnThePhoneDoesNotComeBack() = runBlocking {
        val s = morning()
        import(s)
        val only = saved().single()
        t.db.workouts().deleteSets(only.id)
        t.db.workouts().deleteSession(only.id)
        val items = Items()
        wear().receive(waiting(s), items)
        assertEquals(0, saved().size)
        // Confirmed all the same, so that the watch stops sending it.
        assertEquals(2, items.log.size)
    }

    @Test
    fun aWorkoutThatThisBuildDoesNotKnowIsStillSaved() {
        import(watchSession("arms_day", millisAt(day, 10), millisAt(day, 10, 45)).copy(title = "Arms"))
        val only = saved().single()
        assertEquals("arms_day", only.workoutId)
        assertEquals("Arms", only.title)
    }

    @Test
    fun theSameWorkoutOnPhoneAndWatchCountsOnce() {
        t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 45)))
        import(watchSession("lower_core", millisAt(day, 10, 1), millisAt(day, 10, 44)))
        assertEquals(1, saved().size)
    }
}

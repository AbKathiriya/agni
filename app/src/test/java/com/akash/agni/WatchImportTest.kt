package com.akash.agni

import android.app.Application
import com.akash.agni.data.Plan
import com.akash.agni.domain.SessionSaver
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WatchSet
import com.akash.agni.wear.WearSync
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    private fun import(s: WatchSession) = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val saver = SessionSaver(t.db, HealthConnectManager(app), t.engine)
        WearSync(app, t.db, t.settings, t.engine, saver).importSession(s)
    }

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
        t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 45), kcal = 250.0))
        import(watchSession("lower_core", millisAt(day, 10, 2), millisAt(day, 10, 44)))
        val only = saved().single()
        assertEquals(120, only.avgHr)
        assertEquals(250.0, only.kcal!!, 0.0)
    }
}

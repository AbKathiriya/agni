package com.akash.agni

import android.app.Application
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.akash.agni.domain.ActivityImporter
import com.akash.agni.health.HealthConnectManager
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
import java.time.Instant
import java.time.ZoneId

/** Recordings from Health Connect arriving next to workouts done in Agni. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ImportMergeTest {

    @get:Rule
    val t = TestDb()

    private val day get() = t.daysAgo(1)

    private fun walk(start: Long, end: Long, kcal: Double? = 150.0) = HealthConnectManager.ExternalWorkout(
        id = "hc-1", app = "Samsung Health", title = null, type = ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
        start = Instant.ofEpochMilli(start), end = Instant.ofEpochMilli(end),
        steps = 2000, distanceM = 1500.0, kcal = kcal, avgHr = 100,
    )

    private fun import(w: HealthConnectManager.ExternalWorkout) = runBlocking {
        val importer = ActivityImporter(t.db, HealthConnectManager(RuntimeEnvironment.getApplication()), t.settings)
        importer.import(w, t.settings.settings.first(), ZoneId.systemDefault())
    }

    private fun shown() = runBlocking { t.db.workouts().sessionsOnce(day, day) }

    @Test
    fun aWalkTouchingAStrengthWorkoutLeavesItAlone() {
        t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 45), kcal = 250.0))
        assertTrue(import(walk(millisAt(day, 10, 44), millisAt(day, 11, 15))))
        val (strength, walked) = shown().sortedBy { it.startedAt }
        assertEquals(250.0, strength.kcal!!, 0.0)
        assertEquals(null, strength.avgHr)
        assertEquals(150.0, walked.kcal!!, 0.0)
    }

    @Test
    fun theSameWorkoutFillsGapsWithoutLoweringCalories() {
        t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 45), kcal = 250.0))
        assertFalse(import(walk(millisAt(day, 10), millisAt(day, 10, 44))))
        val only = shown().single()
        assertEquals(250.0, only.kcal!!, 0.0)
        assertEquals(100, only.avgHr)
        assertEquals(1500.0, only.distanceM!!, 0.0)
    }

    @Test
    fun ofTwoOverlappingWorkoutsTheCloserOneGetsTheData() {
        t.add(session(day, "lower_core", millisAt(day, 10), millisAt(day, 10, 30)))
        t.add(session(day, "full_body", millisAt(day, 10, 30), millisAt(day, 11, 30)))
        import(walk(millisAt(day, 10, 10), millisAt(day, 11, 20)))
        val byId = shown().associateBy { it.workoutId }
        assertEquals(150.0, byId.getValue("full_body").kcal!!, 0.0)
        assertEquals(null, byId.getValue("lower_core").kcal)
    }
}

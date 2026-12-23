package com.akash.agni

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.data.Measurement
import com.akash.agni.data.SetLog
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.WorkoutSession
import com.akash.agni.domain.Engine
import com.akash.agni.domain.Snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId

/**
 * A fresh in-memory database and a settings file of its own for each test. Use it as a JUnit rule, in a
 * Robolectric test with `application = Application::class` so AgniApp doesn't seed a second database.
 */
class TestDb : ExternalResource() {

    /** The day the test started. The app reads the clock itself, so data is built around this day. */
    lateinit var today: LocalDate
        private set
    lateinit var db: AgniDatabase
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var engine: Engine
        private set
    private lateinit var dir: File
    private lateinit var scope: CoroutineScope

    override fun before() {
        today = LocalDate.now()
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AgniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dir = Files.createTempDirectory("agni-test").toFile()
        scope = CoroutineScope(Dispatchers.IO + Job())
        settings = SettingsStore(PreferenceDataStoreFactory.create(scope = scope) { File(dir, "settings.preferences_pb") })
        engine = Engine(db, settings)
    }

    override fun after() {
        scope.cancel()
        db.close()
        dir.deleteRecursively()
    }

    /** Skips, rather than fails, a test that happens to run across midnight. */
    fun assumeSameDay() = assumeTrue("the date changed during the test", LocalDate.now() == today)

    fun snapshot(): Snapshot = runBlocking { engine.snapshot().first() }.also {
        assumeSameDay()
    }

    fun daysAgo(n: Int): Long = today.toEpochDay() - n

    fun add(vararg logs: FoodLog) = runBlocking { logs.forEach { db.foodLogs().insert(it) } }

    /** A complete day of food: two meals that add up to [kcal]. */
    fun addFoodDay(day: Long, kcal: Double = 1800.0, protein: Double = 60.0) = add(
        foodLog(day, kcal / 2, Meal.LUNCH, protein = protein / 2),
        foodLog(day, kcal / 2, Meal.DINNER, protein = protein / 2),
    )

    fun add(session: WorkoutSession): Long = runBlocking { db.workouts().insertSession(session) }

    fun add(vararg sets: SetLog) = runBlocking { db.workouts().insertSets(sets.toList()) }

    fun add(vararg measurements: Measurement) = runBlocking { measurements.forEach { db.measurements().insert(it) } }
}

fun foodLog(
    day: Long,
    kcal: Double,
    meal: Meal = Meal.LUNCH,
    name: String = "Food",
    servings: Double = 1.0,
    protein: Double = 0.0,
    carbs: Double = 0.0,
    fat: Double = 0.0,
) = FoodLog(
    day = day, meal = meal, foodId = 1, name = name, unit = "piece", servings = servings,
    kcalPer = kcal / servings, proteinPer = protein / servings, carbsPer = carbs / servings, fatPer = fat / servings,
    loggedAt = 0,
)

/** Millisecond time [hour]:[minute] on an epoch day, in the local zone. */
fun millisAt(day: Long, hour: Int, minute: Int = 0): Long =
    LocalDate.ofEpochDay(day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun session(
    day: Long,
    workoutId: String = "lower_core",
    startedAt: Long = millisAt(day, 10),
    endedAt: Long = millisAt(day, 10, 45),
    completed: Boolean = true,
    source: String = "agni",
    externalId: String? = null,
    hidden: Boolean = false,
    kcal: Double? = null,
) = WorkoutSession(
    day = day, workoutId = workoutId, title = workoutId, startedAt = startedAt, endedAt = endedAt,
    kcal = kcal, completed = completed, source = source, externalId = externalId, hidden = hidden,
)

fun setLog(exerciseId: String, day: Long, reps: Int, weightKg: Double, setIndex: Int = 1, sessionId: Long = 1) =
    SetLog(sessionId = sessionId, exerciseId = exerciseId, setIndex = setIndex, reps = reps, weightKg = weightKg, seconds = 0, day = day)

fun measurement(day: Long, weightKg: Double? = null, waistIn: Double? = null) =
    Measurement(day = day, weightKg = weightKg, waistIn = waistIn)

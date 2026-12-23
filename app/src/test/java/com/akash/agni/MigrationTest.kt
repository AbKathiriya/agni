package com.akash.agni

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.CoachAlert
import com.akash.agni.data.DayRecord
import com.akash.agni.data.GoalType
import com.akash.agni.data.Meal
import com.akash.agni.data.PainReport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Builds a version 1 database by hand (no schema file was exported for it), opens it with the app's own
 * builder, and checks that Room accepts the result and every row is still there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MigrationTest {

    private val context = RuntimeEnvironment.getApplication()
    private var db: AgniDatabase? = null

    @After
    fun close() {
        db?.close()
        context.deleteDatabase("agni.db")
    }

    private val id = "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"

    private val version1 = listOf(
        "CREATE TABLE foods ($id, name TEXT NOT NULL, aliases TEXT NOT NULL, category TEXT NOT NULL, unit TEXT NOT NULL, " +
            "kcal REAL NOT NULL, protein REAL NOT NULL, carbs REAL NOT NULL, fat REAL NOT NULL, custom INTEGER NOT NULL, useCount INTEGER NOT NULL)",
        "CREATE INDEX index_foods_name ON foods (name)",
        "CREATE TABLE food_logs ($id, day INTEGER NOT NULL, meal TEXT NOT NULL, foodId INTEGER NOT NULL, name TEXT NOT NULL, " +
            "unit TEXT NOT NULL, servings REAL NOT NULL, kcalPer REAL NOT NULL, proteinPer REAL NOT NULL, carbsPer REAL NOT NULL, " +
            "fatPer REAL NOT NULL, loggedAt INTEGER NOT NULL)",
        "CREATE INDEX index_food_logs_day ON food_logs (day)",
        "CREATE TABLE saved_meals ($id, name TEXT NOT NULL, meal TEXT NOT NULL)",
        "CREATE TABLE saved_meal_items ($id, savedMealId INTEGER NOT NULL, foodId INTEGER NOT NULL, servings REAL NOT NULL)",
        "CREATE INDEX index_saved_meal_items_savedMealId ON saved_meal_items (savedMealId)",
        "CREATE TABLE workout_sessions ($id, day INTEGER NOT NULL, workoutId TEXT NOT NULL, title TEXT NOT NULL, " +
            "startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, kcal REAL, avgHr INTEGER, completed INTEGER NOT NULL)",
        "CREATE INDEX index_workout_sessions_day ON workout_sessions (day)",
        "CREATE TABLE set_logs ($id, sessionId INTEGER NOT NULL, exerciseId TEXT NOT NULL, setIndex INTEGER NOT NULL, " +
            "reps INTEGER NOT NULL, weightKg REAL NOT NULL, seconds INTEGER NOT NULL, day INTEGER NOT NULL)",
        "CREATE INDEX index_set_logs_sessionId ON set_logs (sessionId)",
        "CREATE INDEX index_set_logs_exerciseId ON set_logs (exerciseId)",
        "CREATE TABLE measurements ($id, day INTEGER NOT NULL, weightKg REAL, waistIn REAL, hipsIn REAL, thighIn REAL)",
        "CREATE INDEX index_measurements_day ON measurements (day)",
        "CREATE TABLE journal (day INTEGER NOT NULL, text TEXT NOT NULL, energy INTEGER NOT NULL, sleepHours REAL, PRIMARY KEY(day))",
        "CREATE TABLE xp_events ($id, day INTEGER NOT NULL, type TEXT NOT NULL, xp INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX index_xp_events_day_type ON xp_events (day, type)",
        "CREATE TABLE rewards ($id, title TEXT NOT NULL, goalType TEXT NOT NULL, target REAL NOT NULL, " +
            "createdDay INTEGER NOT NULL, unlockedDay INTEGER)",
        "CREATE TABLE exercise_media (exerciseId TEXT NOT NULL, gifUrl TEXT, fetchedAt INTEGER NOT NULL, PRIMARY KEY(exerciseId))",
    )

    private val rows = listOf(
        "INSERT INTO foods VALUES (1, 'Rotli', 'roti', 'Bread', 'piece', 100.0, 3.0, 18.0, 2.0, 0, 7)",
        "INSERT INTO food_logs VALUES (1, 20000, 'LUNCH', 1, 'Rotli', 'piece', 3.0, 100.0, 3.0, 18.0, 2.0, 123)",
        "INSERT INTO saved_meals VALUES (1, 'My usual lunch', 'LUNCH')",
        "INSERT INTO saved_meal_items VALUES (1, 1, 1, 3.0)",
        "INSERT INTO workout_sessions VALUES (5, 20000, 'lower_core', 'Lower body + core', 1000, 2000, 250.5, 118, 1)",
        "INSERT INTO set_logs VALUES (1, 5, 'goblet_squat', 1, 12, 11.34, 0, 20000)",
        "INSERT INTO measurements VALUES (1, 20000, 78.4, 35.5, NULL, NULL)",
        "INSERT INTO journal VALUES (20000, 'good day', 4, 7.5)",
        "INSERT INTO xp_events VALUES (1, 20000, 'workout', 60)",
        "INSERT INTO rewards VALUES (1, 'New shoes', 'WORKOUTS', 25.0, 19990, NULL)",
    )

    @Test
    fun fromVersion1KeepsAllData() = runBlocking {
        val file = context.getDatabasePath("agni.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            (version1 + rows).forEach(old::execSQL)
            old.version = 1
        }

        // Opening runs the migration; Room then compares every table with the entities and throws if one differs.
        val opened = AgniDatabase.build(context).also { db = it }

        val session = opened.workouts().sessionsOnce(20000, 20000).single()
        assertEquals(5L, session.id)
        assertEquals("lower_core", session.workoutId)
        assertEquals(250.5, session.kcal!!, 1e-9)
        assertEquals(118, session.avgHr)
        assertEquals(true, session.completed)
        assertEquals("agni", session.source)
        assertEquals(false, session.hidden)
        assertNull(session.externalId)
        assertNull(session.steps)

        assertEquals("goblet_squat", opened.workouts().recentSets("goblet_squat").single().exerciseId)
        assertEquals(7, opened.foods().byId(1)!!.useCount)
        val log = opened.foodLogs().forRangeOnce(20000, 20000).single()
        assertEquals(Meal.LUNCH, log.meal)
        assertEquals(300.0, log.kcal, 1e-9)
        assertEquals(3.0, opened.savedMeals().items(1).single().servings, 1e-9)
        assertEquals(1, opened.savedMeals().count())
        assertEquals(35.5, opened.measurements().all().first().single().waistIn!!, 1e-9)
        assertEquals("good day", opened.journal().forDay(20000).first()!!.text)
        assertEquals(60, opened.xp().total().first())
        assertEquals(GoalType.WORKOUTS, opened.rewards().allOnce().single().goalType)
    }

    /** Version 2 as Room recorded it (app/schemas), with real rows, opened by today's builder. */
    @Test
    fun fromVersion2KeepsAllData() = runBlocking {
        val schema = JSONObject(File("schemas/com.akash.agni.data.AgniDatabase/2.json").readText()).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        val file = context.getDatabasePath("agni.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                fun String.named() = replace("\${TABLE_NAME}", table)
                old.execSQL(entity.getString("createSql").named())
                val indices = entity.optJSONArray("indices")
                for (n in 0 until (indices?.length() ?: 0)) old.execSQL(indices!!.getJSONObject(n).getString("createSql").named())
            }
            // The columns added in version 2 have defaults, so the version 1 rows need their values named.
            rows.filterNot { it.startsWith("INSERT INTO workout_sessions") }.forEach(old::execSQL)
            old.execSQL(
                "INSERT INTO workout_sessions (id, day, workoutId, title, startedAt, endedAt, kcal, avgHr, completed, source, hidden) " +
                    "VALUES (5, 20000, 'lower_core', 'Lower body + core', 1000, 2000, 250.5, 118, 1, 'agni', 0)"
            )
            old.version = 2
        }

        val opened = AgniDatabase.build(context).also { db = it }

        val set = opened.workouts().recentSets("goblet_squat").single()
        assertEquals(12, set.reps)
        assertEquals(11.34, set.weightKg, 1e-9)
        assertNull(set.rir)
        assertEquals("lower_core", opened.workouts().sessionsOnce(20000, 20000).single().workoutId)
        assertEquals(300.0, opened.foodLogs().forRangeOnce(20000, 20000).single().kcal, 1e-9)
        assertEquals(35.5, opened.measurements().all().first().single().waistIn!!, 1e-9)
        assertEquals("good day", opened.journal().forDay(20000).first()!!.text)
        assertEquals(60, opened.xp().total().first())
        assertEquals(emptyList<DayRecord>(), opened.dayRecords().allOnce())

        val record = DayRecord(20000, 1540, "lower_core", stepsMet = true)
        opened.dayRecords().put(record)
        assertEquals(record, opened.dayRecords().byDay(20000))
    }

    /** Version 3 as Room recorded it, opened by today's builder: the new tables arrive, the old rows stay. */
    @Test
    fun fromVersion3KeepsAllData() = runBlocking {
        val schema = JSONObject(File("schemas/com.akash.agni.data.AgniDatabase/3.json").readText()).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        val file = context.getDatabasePath("agni.db")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                fun String.named() = replace("\${TABLE_NAME}", table)
                old.execSQL(entity.getString("createSql").named())
                val indices = entity.optJSONArray("indices")
                for (n in 0 until (indices?.length() ?: 0)) old.execSQL(indices!!.getJSONObject(n).getString("createSql").named())
            }
            rows.filterNot { it.startsWith("INSERT INTO workout_sessions") || it.startsWith("INSERT INTO set_logs") }.forEach(old::execSQL)
            old.execSQL("INSERT INTO set_logs (id, sessionId, exerciseId, setIndex, reps, weightKg, seconds, day, rir) VALUES (1, 5, 'goblet_squat', 1, 12, 11.34, 0, 20000, 2)")
            old.execSQL("INSERT INTO day_records (day, target, planValue) VALUES (20000, 1540, 'lower_core')")
            old.version = 3
        }

        val opened = AgniDatabase.build(context).also { db = it }

        assertEquals(2, opened.workouts().recentSets("goblet_squat").single().rir)
        assertEquals(1540, opened.dayRecords().byDay(20000)!!.target)
        assertEquals(300.0, opened.foodLogs().forRangeOnce(20000, 20000).single().kcal, 1e-9)
        assertEquals(60, opened.xp().total().first())
        assertEquals(0, opened.coach().alertsSince(0).size)
        opened.coach().insertAlert(CoachAlert(at = 1, kind = "GYM_SOON", day = 20000))
        opened.coach().insertPain(PainReport(day = 20000, area = "knee"))
        assertEquals("NONE", opened.coach().alertsSince(0).single().response)
        assertNull(opened.coach().activePainOnce().single().clearedDay)
    }
}

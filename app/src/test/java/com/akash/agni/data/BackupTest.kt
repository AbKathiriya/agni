package com.akash.agni.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class BackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = SettingsStore(context)
    private lateinit var db: AgniDatabase
    private lateinit var backup: Backup
    private var restored = 0
    private val today = LocalDate.now().toEpochDay()

    private fun newDb() = Room.inMemoryDatabaseBuilder(context, AgniDatabase::class.java)
        .allowMainThreadQueries().build()

    @Before
    fun setUp() = runBlocking {
        db = newDb()
        backup = Backup(context, db, settings) { restored++ }
        backup.safetyCopy.delete()
        // The DataStore is one per process, so start every test from nothing.
        settings.importRaw(emptyMap())
        // The app pins the start day at launch, so it is always there.
        settings.ensureStartDay()
    }

    @After
    fun tearDown() = db.close()

    private val sql get() = db.openHelper.writableDatabase

    private suspend fun export(from: Backup = backup): String =
        ByteArrayOutputStream().also { from.export(it) }.toString("UTF-8")

    private suspend fun restore(json: String, into: Backup = backup) = into.restore(json.byteInputStream())

    /** The parts of a file that describe the data, without the time it was written. */
    private fun data(json: String) = json.replace(Regex("\"exportedAt\":\"[^\"]*\","), "")

    private fun tables(): List<String> = sql.query(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT IN " +
            "('android_metadata','room_master_table','sqlite_sequence') ORDER BY name"
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    private fun count(table: String): Int =
        sql.query("SELECT COUNT(*) FROM `$table`").use { it.moveToFirst(); it.getInt(0) }

    private fun wipe() = tables().forEach { sql.execSQL("DELETE FROM `$it`") }

    /** Two rows in every table, whatever its columns are, with awkward values and nulls. */
    private fun fillEveryTable() {
        for (table in tables()) {
            val columns = sql.query("PRAGMA table_info(`$table`)").use { c ->
                buildList { while (c.moveToNext()) add(Triple(c.getString(1), c.getString(2).uppercase(), c.getInt(3) != 0)) }
            }
            for (row in 1..2) {
                val values: List<Any?> = columns.map { (name, type, notNull) ->
                    when {
                        name == "id" || name == "day" && table == "journal" -> 100L * row
                        !notNull && row == 2 -> null
                        "INT" in type -> -7L * row
                        "REAL" in type -> if (row == 1) -2.0 else 1.0e-9
                        "BLOB" in type -> byteArrayOf(0, -1, row.toByte())
                        else -> "$row \"quoted\" \\ / \n\t रोटली 🫓 {[,]} null 1.0"
                    }
                }
                sql.execSQL(
                    "INSERT INTO `$table` (${columns.joinToString { "`${it.first}`" }}) VALUES (${columns.joinToString { "?" }})",
                    values.toTypedArray(),
                )
            }
        }
    }

    private suspend fun addRealRows() {
        val food = db.foods().insert(Food(name = "Rotli", category = "Bread", unit = "piece", kcal = 110.0, protein = 3.0, carbs = 18.0, fat = 3.5))
        db.foodLogs().insert(
            FoodLog(day = today, meal = Meal.DINNER, foodId = food, name = "Rotli", unit = "piece", servings = 3.0, kcalPer = 110.0, proteinPer = 3.0, carbsPer = 18.0, fatPer = 3.5)
        )
        db.rewards().insert(Reward(title = "Shoes", goalType = GoalType.WAIST_DOWN_IN, target = 2.0, createdDay = today))
        db.measurements().insert(Measurement(day = today, weightKg = 77.6))
        db.measurements().insert(Measurement(day = today, waistIn = 34.0))
        db.workouts().insertSession(WorkoutSession(day = today, workoutId = "a", title = "Legs", startedAt = 1, endedAt = 2))
        db.workouts().insertSession(WorkoutSession(day = today, workoutId = "b", title = "Gone", startedAt = 3, endedAt = 4, hidden = true))
    }

    @Test
    fun roundTripOverEveryTableIncludingNewOnes() = runBlocking {
        // Stands for a table that a later version adds.
        sql.execSQL("CREATE TABLE later_table (id INTEGER PRIMARY KEY AUTOINCREMENT, b BLOB, x REAL, t TEXT)")
        fillEveryTable()
        settings.setLastExportDay(today)
        val before = export()
        for (t in tables()) assertTrue("$t is missing from the file", JSONObject(before).getJSONObject("tables").has(t))

        wipe()
        restore(before)

        assertEquals(data(before), data(export()))
        for (t in tables()) assertEquals(t, 2, count(t))
        sql.query("SELECT b, x, typeof(x) FROM later_table WHERE id = 100").use {
            it.moveToFirst()
            assertArrayEquals(byteArrayOf(0, -1, 1), it.getBlob(0))
            assertEquals(-2.0, it.getDouble(1), 0.0)
            assertEquals("real", it.getString(2))
        }
    }

    @Test
    fun enumsReadBackAndSummaryCountsWhatTheUserSees() = runBlocking {
        addRealRows()
        val file = export()
        val info = backup.inspect(file.byteInputStream())
        assertTrue(info.canRestore)
        assertNotNull(info.exportedAt)
        assertEquals(1, info.summary!!.foodEntries)
        assertEquals(1, info.summary!!.workouts)
        assertEquals(1, info.summary!!.weighIns)

        wipe()
        restore(file)

        assertEquals(Meal.DINNER, db.foodLogs().forRangeOnce(today, today).single().meal)
        assertEquals(GoalType.WAIST_DOWN_IN, db.rewards().allOnce().single().goalType)
        assertEquals(1, restored)
    }

    @Test
    fun ignoredWeighInsAreExportedAndRestored() = runBlocking {
        val health = context.getSharedPreferences("health", Context.MODE_PRIVATE)
        health.edit().putStringSet("ignored_weights", setOf("abc", "def")).commit()
        addRealRows()
        val file = export()
        health.edit().clear().commit()

        restore(file)

        assertEquals(setOf("abc", "def"), health.getStringSet("ignored_weights", null))
        assertFalse("health.ignored_weights" in settings.exportRaw())

        // A file from before the list was saved leaves this phone's list alone.
        val older = JSONObject(file).apply { getJSONObject("settings").remove("health.ignored_weights") }
        restore(older.toString())
        assertEquals(setOf("abc", "def"), health.getStringSet("ignored_weights", null))
        health.edit().clear().commit()
        Unit
    }

    @Test
    fun badFilesChangeNothing() = runBlocking {
        addRealRows()
        val good = export()
        db.measurements().insert(Measurement(day = today, weightKg = 70.0))
        val now = data(export())

        val bad = listOf(
            good.substring(0, good.length / 3),
            good.substring(0, good.length - 1),
            good + "x",
            "",
            "not json",
            "[1,2]",
            "{}",
            good.replace("\"app\":\"agni\"", "\"app\":\"other\""),
            good.replace("\"format\":1,", "\"format\":2,"),
            good.replace("\"dbVersion\":${sql.version},", "\"dbVersion\":${sql.version + 1},"),
        )
        bad.forEachIndexed { i, file ->
            assertFalse("file $i", file == good)
            assertFalse("file $i", backup.inspect(file.byteInputStream()).canRestore)
            val result = runCatching { restore(file) }
            assertTrue("file $i", result.exceptionOrNull() is Backup.Refused)
            assertEquals("file $i", now, data(export()))
        }
        assertFalse(backup.safetyCopy.exists())
        assertEquals(0, restored)
    }

    @Test
    fun aFailedInsertRollsEverythingBack() = runBlocking {
        addRealRows()
        val json = JSONObject(export())
        // Two rows with the same id: the file parses, but the second insert fails.
        val rows = json.getJSONObject("tables").getJSONObject("measurements").getJSONArray("rows")
        rows.put(rows.getJSONArray(0))
        db.measurements().insert(Measurement(day = today, weightKg = 70.0))
        val now = data(export())

        assertTrue(runCatching { restore(json.toString()) }.isFailure)

        assertEquals(now, data(export()))
        assertFalse(backup.safetyCopy.exists())
    }

    @Test
    fun aFileWithoutSomeColumnsAndWithUnknownOnesRestores() = runBlocking {
        addRealRows()
        val json = JSONObject(export())
        val sessions = json.getJSONObject("tables").getJSONObject("workout_sessions")
        val names = sessions.getJSONArray("columns").let { a -> (0 until a.length()).map(a::getString) }
        val keep = names.filter { it !in setOf("hidden", "steps", "source") }
        val rows = sessions.getJSONArray("rows")
        val changed = JSONArray()
        for (r in 0 until rows.length()) {
            val row = JSONArray()
            keep.forEach { row.put(rows.getJSONArray(r).get(names.indexOf(it))) }
            changed.put(row.put("from the future"))
        }
        sessions.put("columns", JSONArray(keep + "mood")).put("rows", changed)
        json.getJSONObject("tables").put("unknown_table", JSONObject().put("columns", JSONArray()).put("rows", JSONArray()))
        json.getJSONObject("tables").remove("rewards")

        wipe()
        restore(json.toString())

        val restoredSessions = db.workouts().sessionsOnce(today, today)
        assertEquals(2, restoredSessions.size)
        assertEquals(listOf(false, false), restoredSessions.map { it.hidden })
        assertEquals(listOf(null, null), restoredSessions.map { it.steps })
        assertEquals(0, count("rewards"))
    }

    @Test
    fun theFoodListNeverBecomesEmpty() = runBlocking {
        addRealRows()
        val noRows = JSONObject(export()).apply { getJSONObject("tables").getJSONObject("foods").put("rows", JSONArray()) }
        val noTable = JSONObject(export()).apply { getJSONObject("tables").remove("foods") }
        for (file in listOf(noRows, noTable)) {
            assertTrue(runCatching { restore(file.toString()) }.exceptionOrNull() is Backup.Refused)
            assertEquals(1, count("foods"))
        }
    }

    @Test
    fun newIdsDoNotCollideAfterARestore() = runBlocking {
        addRealRows()
        repeat(5) { db.measurements().insert(Measurement(day = today, weightKg = 80.0 + it)) }
        val file = export()
        // A new phone: nothing has ever been inserted there.
        val other = newDb()
        try {
            restore(file, Backup(context, other, settings))
            val ids = other.measurements().all().first().map { it.id }
            val id = other.measurements().insert(Measurement(day = today, weightKg = 75.0))
            assertTrue(id > ids.max())
        } finally {
            other.close()
        }
    }

    @Test
    fun settingsAndPlanChangesComeBack() = runBlocking {
        addRealRows()
        val wanted = Settings(
            themeMode = ThemeMode.DARK, heightCm = 170.0, age = 34,
            treatName = "Pizza = \"yes\"\nplease", startDay = today - 10, weightUnit = WeightUnit.LB,
            planOverrides = mapOf(today to "rest", today + 1 to "activity:Cricket"),
        )
        settings.update { wanted }
        val saved = settings.settings.first()
        // Keys that this version does not know about.
        settings.importRaw(settings.exportRaw() + mapOf("flag" to true, "ratio" to 1.5f, "names" to setOf("a", "b")))
        val raw = settings.exportRaw()
        val file = export()

        settings.importRaw(mapOf("age" to 99, "added_later" to 1))
        restore(file)

        assertEquals(saved, settings.settings.first())
        assertEquals(raw, settings.exportRaw() - SettingsStore.LAST_EXPORT)
        assertEquals(today, settings.lastExportDay.first())
    }

    @Test
    fun theSafetyCopyUndoesARestore() = runBlocking {
        addRealRows()
        val old = export()
        db.measurements().insert(Measurement(day = today, weightKg = 70.0))
        val before = data(export())

        restore(old)
        assertEquals(2, count("measurements"))

        backup.safetyCopy.inputStream().use { backup.restore(it) }
        assertEquals(3, count("measurements"))
        assertEquals(before.substringAfter("\"tables\""), data(export()).substringAfter("\"tables\""))
    }

    @Test
    fun screensSeeTheRestoredData() = runBlocking {
        addRealRows()
        val file = export()
        wipe()
        val seen = Channel<Int>(Channel.UNLIMITED)
        val watching = launch(Dispatchers.IO) { db.measurements().all().collect { seen.send(it.size) } }
        try {
            withTimeout(5_000) {
                while (seen.receive() != 0) Unit
                restore(file)
                while (seen.receive() != 2) Unit
            }
        } finally {
            watching.cancel()
        }
    }

    @Test
    fun aFileWithoutAPlanStartKeepsTheOneThereIs() = runBlocking {
        addRealRows()
        val old = export()
        assertFalse(old.contains(SettingsStore.PLAN_START))
        settings.importRaw(settings.exportRaw() + (SettingsStore.PLAN_START to today - 30))
        restore(old)
        assertEquals(today - 30, settings.planStartDay.first())
    }
}

package com.akash.agni.data

import android.content.Context
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId

/**
 * All of the user's data as one JSON file, and a restore that replaces all of it.
 *
 * The dump reads the tables and columns from SQLite itself and the settings from the raw DataStore,
 * so tables, columns and keys added by later versions are included without a change here. A new
 * NOT NULL column should declare `@ColumnInfo(defaultValue = ...)`: older files get that value
 * (without it they get 0 or ""). A migration that renames or converts data is not applied to old
 * files, so it needs its own step in [insert].
 */
class Backup(
    private val context: Context,
    private val db: AgniDatabase,
    private val settings: SettingsStore,
    private val onRestored: suspend () -> Unit = {},
) {
    /** Row counts per table, plus the three numbers the user knows their data by. */
    data class Summary(
        val counts: Map<String, Int>,
        val foodEntries: Int,
        val workouts: Int,
        val weighIns: Int,
    )

    /** What a file holds. [problem] says in plain words why it can't be restored, or is null. */
    data class Info(
        val appVersion: String? = null,
        val exportedAt: Instant? = null,
        val summary: Summary? = null,
        val problem: String? = null,
    ) {
        val canRestore get() = problem == null
    }

    /** A refusal whose message can be shown as it is. Nothing was changed. */
    class Refused(message: String) : Exception(message)

    /** The data as it was before the last restore. */
    val safetyCopy: File get() = File(context.filesDir, "before-restore.json")

    suspend fun export(out: OutputStream): Summary = locked {
        val raw = settings.exportRaw() + ignoredWeights()
        val dump = db.withTransaction { snapshot(db.openHelper.writableDatabase, raw) }
        write(dump, out, isSafetyCopy = false)
        dump.summary()
    }

    suspend fun inspect(input: InputStream): Info = locked {
        try {
            val dump = parse(input)
            Info(dump.appVersion, dump.exportedAt, dump.summary(), problem(dump))
        } catch (e: Refused) {
            Info(problem = e.message)
        }
    }

    /**
     * Replaces everything with the file's data. The whole file is read and checked first; the tables
     * then change in one transaction, so a bad file or a failed insert leaves the data as it was.
     */
    suspend fun restore(input: InputStream): Summary = locked {
        val dump = parse(input)
        problem(dump)?.let { throw Refused(it) }
        val rawNow = settings.exportRaw() + ignoredWeights()
        val lastExport = settings.lastExportDay.first()

        val previous = File(context.filesDir, "before-restore.old")
        var copied = false
        try {
            db.withTransaction {
                val sql = db.openHelper.writableDatabase
                sql.execSQL("PRAGMA defer_foreign_keys = TRUE")
                // Inside the transaction, so nothing can be written between the copy and the delete.
                saveSafetyCopy(snapshot(sql, rawNow), previous)
                copied = true
                val tables = userTables(sql)
                tables.forEach { sql.execSQL("DELETE FROM `$it`") }
                // sqlite_sequence is left alone: it only grows, so new ids never collide.
                tables.forEach { name -> dump.tables[name]?.let { insert(sql, name, it) } }
            }
        } catch (e: Throwable) {
            // Nothing changed, so the copy from the restore before this one is still the useful one.
            if (copied) safetyCopy.delete()
            if (previous.exists() && !safetyCopy.exists()) previous.renameTo(safetyCopy)
            throw e
        }
        previous.delete()

        // Settings go after the commit: DataStore can't join a database transaction, and the database
        // part is the one that can fail. If it does, the settings have not been touched.
        val fileDay = dump.exportedAt?.takeIf { !dump.isSafetyCopy }
            ?.atZone(ZoneId.systemDefault())?.toLocalDate()?.toEpochDay()
        val newest = listOfNotNull(lastExport, fileDay, dump.settings[SettingsStore.LAST_EXPORT] as? Long).maxOrNull()
        // The weekly backup's folder is a permission of this install, so it is not taken from the file.
        fun ofBackup(key: String) = key.startsWith(SettingsStore.BACKUP_PREFIX)
        // Kept outside the settings store. A file from before this was saved leaves this phone's list alone.
        (dump.settings[IGNORED_WEIGHTS] as? Set<*>)?.let { ids ->
            health.edit().putStringSet(HEALTH_IGNORED, ids.filterIsInstance<String>().toSet()).apply()
        }
        val restored = dump.settings.filterKeys { !ofBackup(it) && it != IGNORED_WEIGHTS } +
            rawNow.filterKeys(::ofBackup)
        // A file from before the plan had a start day must not send you back to week 1.
        val planStart = rawNow.filterKeys { it == SettingsStore.PLAN_START && it !in dump.settings }
        settings.importRaw(
            planStart + if (newest == null) restored else restored + (SettingsStore.LAST_EXPORT to newest)
        )
        settings.ensureStartDay()

        db.invalidationTracker.refreshVersionsAsync()
        onRestored()
        dump.summary()
    }

    /** The weigh-ins from other apps he removed here, so that Health Connect doesn't bring them back. */
    private val health get() = context.getSharedPreferences("health", Context.MODE_PRIVATE)

    private fun ignoredWeights(): Map<String, Any> =
        mapOf(IGNORED_WEIGHTS to health.getStringSet(HEALTH_IGNORED, null).orEmpty().toSet())

    // ---- database ----

    private class Table(val columns: List<String>, val rows: List<Array<Any?>>)

    private class Dump(
        val dbVersion: Int,
        val appVersion: String?,
        val exportedAt: Instant?,
        val isSafetyCopy: Boolean,
        val settings: Map<String, Any>,
        val tables: Map<String, Table>,
    ) {
        fun summary(): Summary {
            fun count(table: String, column: String, test: (Any?) -> Boolean): Int {
                val t = tables[table] ?: return 0
                val i = t.columns.indexOf(column)
                return if (i < 0) t.rows.size else t.rows.count { test(it[i]) }
            }
            return Summary(
                counts = tables.mapValues { it.value.rows.size },
                foodEntries = tables["food_logs"]?.rows?.size ?: 0,
                workouts = count("workout_sessions", "hidden") { it != 1L },
                weighIns = count("measurements", "weightKg") { it != null },
            )
        }
    }

    private fun problem(d: Dump): String? = when {
        d.dbVersion > db.openHelper.readableDatabase.version -> NEWER
        d.tables["foods"]?.rows.isNullOrEmpty() -> "This export has no foods, so it can't be restored."
        else -> null
    }

    private fun userTables(sql: SupportSQLiteDatabase): List<String> =
        sql.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
            buildList {
                while (c.moveToNext()) {
                    val name = c.getString(0)
                    if (name !in INTERNAL_TABLES && !name.startsWith("sqlite_")) add(name)
                }
            }
        }

    private fun snapshot(sql: SupportSQLiteDatabase, rawSettings: Map<String, Any>): Dump {
        val tables = userTables(sql).associateWith { name ->
            sql.query("SELECT * FROM `$name`").use { c ->
                val rows = ArrayList<Array<Any?>>(c.count)
                while (c.moveToNext()) {
                    rows += Array(c.columnCount) { i ->
                        when (c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_NULL -> null
                            android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                            android.database.Cursor.FIELD_TYPE_BLOB -> c.getBlob(i)
                            else -> c.getString(i)
                        }
                    }
                }
                Table(c.columnNames.toList(), rows)
            }
        }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        return Dump(sql.version, version, Instant.now(), false, rawSettings, tables)
    }

    private class Column(val name: String, val type: String, val notNull: Boolean, val hasDefault: Boolean, val key: Boolean)

    private fun columns(sql: SupportSQLiteDatabase, table: String): List<Column> =
        sql.query("PRAGMA table_info(`$table`)").use { c ->
            fun index(n: String) = c.getColumnIndexOrThrow(n)
            buildList {
                while (c.moveToNext()) {
                    add(
                        Column(
                            name = c.getString(index("name")),
                            type = c.getString(index("type")).uppercase(),
                            notNull = c.getInt(index("notnull")) != 0,
                            hasDefault = !c.isNull(index("dflt_value")),
                            key = c.getInt(index("pk")) != 0,
                        )
                    )
                }
            }
        }

    /** Inserts by column name: columns the database doesn't have are dropped, missing ones filled. */
    private fun insert(sql: SupportSQLiteDatabase, name: String, table: Table) {
        val columns = columns(sql, name)
        val positions = columns.map { table.columns.indexOf(it.name) }
        for (row in table.rows) {
            val names = mutableListOf<String>()
            val values = mutableListOf<Any?>()
            columns.forEachIndexed { n, column ->
                val at = positions[n]
                val value = if (at < 0) null else row[at]
                when {
                    value != null || (at >= 0 && !column.notNull) -> { names += column.name; values += value }
                    // Left out of the statement, SQLite uses the default, NULL or the next id.
                    column.hasDefault || !column.notNull || column.key -> Unit
                    else -> { names += column.name; values += empty(column.type) }
                }
            }
            sql.execSQL(
                "INSERT INTO `$name` (${names.joinToString { "`$it`" }}) VALUES (${names.joinToString { "?" }})",
                values.toTypedArray(),
            )
        }
    }

    private fun empty(type: String): Any = when {
        "INT" in type -> 0L
        "CHAR" in type || "TEXT" in type || "CLOB" in type -> ""
        "BLOB" in type -> ByteArray(0)
        else -> 0.0
    }

    // ---- file ----

    private fun saveSafetyCopy(dump: Dump, previous: File) {
        val part = File(context.filesDir, "before-restore.part")
        FileOutputStream(part).use {
            write(dump, it, isSafetyCopy = true)
            it.fd.sync()
        }
        previous.delete()
        if (safetyCopy.exists()) check(safetyCopy.renameTo(previous))
        check(part.renameTo(safetyCopy)) { "Could not keep a copy of your data" }
    }

    private fun write(dump: Dump, out: OutputStream, isSafetyCopy: Boolean) {
        val w = JsonWriter(out.writer(Charsets.UTF_8))
        w.beginObject()
        w.name("app").value(APP)
        w.name("format").value(FORMAT.toLong())
        w.name("dbVersion").value(dump.dbVersion.toLong())
        w.name("appVersion").value(dump.appVersion)
        w.name("exportedAt").value(dump.exportedAt.toString())
        if (isSafetyCopy) w.name("safetyCopy").value(true)
        w.name("settings").beginObject()
        dump.settings.toSortedMap().forEach { (key, value) -> w.name(key); writeSetting(w, value) }
        w.endObject()
        w.name("tables").beginObject()
        dump.tables.forEach { (name, table) ->
            w.name(name).beginObject()
            w.name("columns").beginArray()
            table.columns.forEach { w.value(it) }
            w.endArray()
            w.name("rows").beginArray()
            table.rows.forEach { row ->
                w.beginArray()
                row.forEach { writeValue(w, it) }
                w.endArray()
            }
            w.endArray()
            w.endObject()
        }
        w.endObject()
        w.endObject()
        w.flush()
    }

    /** A double always has a "." or an exponent, which is how it is told apart from a long. */
    private fun writeValue(w: JsonWriter, v: Any?) {
        when (v) {
            null -> w.nullValue()
            is Long -> w.value(v)
            is Double -> if (v.isNaN() || v.isInfinite()) {
                w.beginObject().name("d").value(v.toString()).endObject()
            } else w.value(v)
            is ByteArray -> w.beginObject().name("b64").value(Base64.encodeToString(v, Base64.NO_WRAP)).endObject()
            else -> w.value(v.toString())
        }
    }

    private fun readValue(r: JsonReader): Any? = when (r.peek()) {
        JsonToken.NULL -> { r.nextNull(); null }
        JsonToken.STRING -> r.nextString()
        JsonToken.NUMBER -> r.nextString().let { text ->
            if (text.any { it == '.' || it == 'e' || it == 'E' }) text.toDouble() else text.toLong()
        }
        else -> {
            r.beginObject()
            val kind = r.nextName()
            val text = r.nextString()
            r.endObject()
            when (kind) {
                "b64" -> Base64.decode(text, Base64.NO_WRAP)
                "d" -> text.toDouble()
                else -> throw Refused(DAMAGED)
            }
        }
    }

    private fun writeSetting(w: JsonWriter, v: Any) {
        w.beginArray()
        when (v) {
            is Int -> w.value("int").value(v.toLong())
            is Long -> w.value("long").value(v)
            is Double -> w.value("double").value(v.toString())
            is Float -> w.value("float").value(v.toString())
            is Boolean -> w.value("boolean").value(v)
            is String -> w.value("string").value(v)
            is ByteArray -> w.value("bytes").value(Base64.encodeToString(v, Base64.NO_WRAP))
            is Set<*> -> {
                w.value("strings").beginArray()
                v.map { it.toString() }.sorted().forEach { w.value(it) }
                w.endArray()
            }
            else -> error("Unknown setting type")
        }
        w.endArray()
    }

    private fun readSetting(r: JsonReader): Any {
        r.beginArray()
        val value: Any = when (r.nextString()) {
            "int" -> r.nextInt()
            "long" -> r.nextLong()
            "double" -> r.nextString().toDouble()
            "float" -> r.nextString().toFloat()
            "boolean" -> r.nextBoolean()
            "string" -> r.nextString()
            "bytes" -> Base64.decode(r.nextString(), Base64.NO_WRAP)
            "strings" -> {
                val set = mutableSetOf<String>()
                r.beginArray()
                while (r.hasNext()) set += r.nextString()
                r.endArray()
                set
            }
            else -> throw Refused(DAMAGED)
        }
        r.endArray()
        return value
    }

    private fun readTable(r: JsonReader): Table {
        var columns: List<String>? = null
        var rows: List<Array<Any?>>? = null
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "columns" -> {
                    val list = mutableListOf<String>()
                    r.beginArray()
                    while (r.hasNext()) list += r.nextString()
                    r.endArray()
                    columns = list
                }
                "rows" -> {
                    val list = mutableListOf<Array<Any?>>()
                    r.beginArray()
                    while (r.hasNext()) {
                        val row = mutableListOf<Any?>()
                        r.beginArray()
                        while (r.hasNext()) row += readValue(r)
                        r.endArray()
                        list += row.toTypedArray()
                    }
                    r.endArray()
                    rows = list
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        val c = columns ?: throw Refused(DAMAGED)
        val all = rows ?: throw Refused(DAMAGED)
        if (all.any { it.size != c.size }) throw Refused(DAMAGED)
        return Table(c, all)
    }

    /** Reads and checks the whole file. Throws [Refused]; never touches the data. */
    private fun parse(input: InputStream): Dump = try {
        val r = JsonReader(input.reader(Charsets.UTF_8))
        var app: String? = null
        var format: Int? = null
        var dbVersion: Int? = null
        var appVersion: String? = null
        var exportedAt: Instant? = null
        var safety = false
        var raw: Map<String, Any>? = null
        var tables: Map<String, Table>? = null
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "app" -> app = r.nextString().also { if (it != APP) throw Refused(NOT_AGNI) }
                "format" -> format = r.nextInt().also { if (it > FORMAT) throw Refused(NEWER) }
                "dbVersion" -> dbVersion = r.nextInt()
                "appVersion" -> appVersion = readValue(r) as? String
                "exportedAt" -> exportedAt = Instant.parse(r.nextString())
                "safetyCopy" -> safety = r.nextBoolean()
                "settings" -> raw = buildMap {
                    r.beginObject()
                    while (r.hasNext()) put(r.nextName(), readSetting(r))
                    r.endObject()
                }
                "tables" -> tables = buildMap {
                    r.beginObject()
                    while (r.hasNext()) put(r.nextName(), readTable(r))
                    r.endObject()
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        if (r.peek() != JsonToken.END_DOCUMENT) throw Refused(DAMAGED)
        if (app == null) throw Refused(NOT_AGNI)
        if (format == null) throw Refused(DAMAGED)
        Dump(
            dbVersion ?: throw Refused(DAMAGED), appVersion, exportedAt, safety,
            raw ?: throw Refused(DAMAGED), tables ?: throw Refused(DAMAGED),
        )
    } catch (e: Refused) {
        throw e
    } catch (e: Exception) {
        // A cut or foreign file fails in many ways (end of file, wrong token, bad number).
        throw Refused(DAMAGED)
    }

    private suspend fun <T> locked(block: suspend () -> T): T = withContext(Dispatchers.IO) { lock.withLock { block() } }

    companion object {
        private const val HEALTH_IGNORED = "ignored_weights"
        private const val IGNORED_WEIGHTS = "health.ignored_weights"
        private const val APP = "agni"
        const val FORMAT = 1
        private val INTERNAL_TABLES = setOf("android_metadata", "room_master_table", "sqlite_sequence")
        private const val DAMAGED = "This file is damaged, not complete, or not an Agni export."
        private const val NOT_AGNI = "This is not an Agni export."
        private const val NEWER = "This export is from a newer version of Agni. Update the app, then try again."

        /** One export or restore at a time, whoever asks. */
        private val lock = Mutex()
    }
}

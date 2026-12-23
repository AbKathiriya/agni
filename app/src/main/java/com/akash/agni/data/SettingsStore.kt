package com.akash.agni.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.akash.agni.backup.AutoBackupState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val heightCm: Double = 168.9,  // 5'6.5"
    val age: Int = 33,
    val male: Boolean = true,
    val activity: Double = 1.2,    // desk job
    val deficit: Int = 500,
    val targetOverride: Int = 0,   // 0 = calculated
    val proteinTarget: Int = 100,
    val stepGoal: Int = 8000,
    val treatName: String = "Saturday thali",
    val treatKcal: Int = 400,
    val startDay: Long = LocalDate.now().toEpochDay(),
    val startWeightKg: Double = 80.0,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val lengthUnit: LengthUnit = LengthUnit.IN,
    /** Per-date plan changes: epoch day -> workout id, "activity:<name>" or "rest". */
    val planOverrides: Map<Long, String> = emptyMap(),
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val store: DataStore<Preferences>) {
    /** The app's settings file. Tests pass their own store instead. */
    constructor(context: Context) : this(context.dataStore)

    private object K {
        val theme = stringPreferencesKey("theme")
        val height = doublePreferencesKey("height_cm")
        val age = intPreferencesKey("age")
        val male = intPreferencesKey("male")
        val activity = doublePreferencesKey("activity")
        val deficit = intPreferencesKey("deficit")
        val targetOverride = intPreferencesKey("target_override")
        val protein = intPreferencesKey("protein")
        val steps = intPreferencesKey("steps")
        val treatName = stringPreferencesKey("treat_name")
        val treatKcal = intPreferencesKey("treat_kcal")
        val startDay = longPreferencesKey("start_day")
        val startWeight = doublePreferencesKey("start_weight")
        val weightUnit = stringPreferencesKey("weight_unit")
        val lengthUnit = stringPreferencesKey("length_unit")
        val overrides = stringPreferencesKey("plan_overrides")
    }

    val settings: Flow<Settings> = store.data.map(::read)

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            themeMode = p[K.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            heightCm = p[K.height] ?: d.heightCm,
            age = p[K.age] ?: d.age,
            male = (p[K.male] ?: 1) == 1,
            activity = p[K.activity] ?: d.activity,
            deficit = p[K.deficit] ?: d.deficit,
            targetOverride = p[K.targetOverride] ?: d.targetOverride,
            proteinTarget = p[K.protein] ?: d.proteinTarget,
            stepGoal = p[K.steps] ?: d.stepGoal,
            treatName = p[K.treatName] ?: d.treatName,
            treatKcal = p[K.treatKcal] ?: d.treatKcal,
            startDay = p[K.startDay] ?: d.startDay,
            startWeightKg = p[K.startWeight] ?: d.startWeightKg,
            weightUnit = p[K.weightUnit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: d.weightUnit,
            lengthUnit = p[K.lengthUnit]?.let { runCatching { LengthUnit.valueOf(it) }.getOrNull() } ?: d.lengthUnit,
            planOverrides = p[K.overrides].orEmpty().lines().mapNotNull { line ->
                val (day, value) = line.split("=", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                day.toLongOrNull()?.let { it to value }
            }.toMap(),
        )
    }

    private fun write(p: MutablePreferences, s: Settings) {
        p[K.theme] = s.themeMode.name
        p[K.height] = s.heightCm
        p[K.age] = s.age
        p[K.male] = if (s.male) 1 else 0
        p[K.activity] = s.activity
        p[K.deficit] = s.deficit
        p[K.targetOverride] = s.targetOverride
        p[K.protein] = s.proteinTarget
        p[K.steps] = s.stepGoal
        p[K.treatName] = s.treatName
        p[K.treatKcal] = s.treatKcal
        p[K.startDay] = s.startDay
        p[K.startWeight] = s.startWeightKg
        p[K.weightUnit] = s.weightUnit.name
        p[K.lengthUnit] = s.lengthUnit.name
        // Every change is kept: dropping old ones would turn a moved workout into a missed one.
        p[K.overrides] = s.planOverrides.entries
            .joinToString("\n") { (day, v) -> "$day=" + v.replace("\n", " ") }
    }

    /** Pins the start day on first launch so streaks and the calorie bank have a fixed origin. */
    suspend fun ensureStartDay() {
        store.edit { p -> if (p[K.startDay] == null) p[K.startDay] = LocalDate.now().toEpochDay() }
    }

    suspend fun update(transform: (Settings) -> Settings) {
        store.edit { p -> write(p, transform(read(p))) }
    }

    /** The day of the last export the user made, or null. */
    val lastExportDay: Flow<Long?> = store.data.map { it[longPreferencesKey(LAST_EXPORT)] }

    suspend fun setLastExportDay(day: Long) {
        store.edit { it[longPreferencesKey(LAST_EXPORT)] = day }
    }

    /** The first day of the current exercise plan: week 1 of [com.akash.agni.coach.Progression]. */
    val planStartDay: Flow<Long> = store.data.map { it[longPreferencesKey(PLAN_START)] ?: LocalDate.now().toEpochDay() }

    suspend fun ensurePlanStart() {
        store.edit { p -> if (p[longPreferencesKey(PLAN_START)] == null) p[longPreferencesKey(PLAN_START)] = LocalDate.now().toEpochDay() }
    }

    /** Every stored key with its typed value, for [Backup]; new keys are included by themselves. */
    suspend fun exportRaw(): Map<String, Any> =
        store.data.first().asMap().entries.associate { (key, value) -> key.name to value }

    /** Replaces every stored key with [values]. */
    suspend fun importRaw(values: Map<String, Any>) {
        store.edit { p ->
            p.clear()
            values.forEach { (name, value) ->
                when (value) {
                    is Int -> p[intPreferencesKey(name)] = value
                    is Long -> p[longPreferencesKey(name)] = value
                    is Double -> p[doublePreferencesKey(name)] = value
                    is Float -> p[floatPreferencesKey(name)] = value
                    is Boolean -> p[booleanPreferencesKey(name)] = value
                    is String -> p[stringPreferencesKey(name)] = value
                    is ByteArray -> p[byteArrayPreferencesKey(name)] = value
                    is Set<*> -> p[stringSetPreferencesKey(name)] = value.map { it.toString() }.toSet()
                }
            }
        }
    }

    companion object {
        const val LAST_EXPORT = "last_export_day"
        const val PLAN_START = "plan_start_day"

        /** Keys of the weekly backup. They belong to this phone, so a restore keeps them. */
        const val BACKUP_PREFIX = "backup_"
    }

    // ---- weekly backup (plan item 7.5) ----

    private object B {
        val on = booleanPreferencesKey("${BACKUP_PREFIX}on")
        val folder = stringPreferencesKey("${BACKUP_PREFIX}folder")
        val folderName = stringPreferencesKey("${BACKUP_PREFIX}folder_name")
        val lastDay = longPreferencesKey("${BACKUP_PREFIX}last_day")
        val error = stringPreferencesKey("${BACKUP_PREFIX}error")
        val failedWeeks = intPreferencesKey("${BACKUP_PREFIX}failed_weeks")
        val failedDay = longPreferencesKey("${BACKUP_PREFIX}failed_day")
        val notified = booleanPreferencesKey("${BACKUP_PREFIX}notified")
    }

    val autoBackup: Flow<AutoBackupState> = store.data.map(::readBackup)

    suspend fun updateAutoBackup(transform: (AutoBackupState) -> AutoBackupState) {
        store.edit { p ->
            val s = transform(readBackup(p))
            fun <T> set(key: Preferences.Key<T>, value: T?) { if (value == null) p.remove(key) else p[key] = value }
            set(B.on, s.on)
            set(B.folder, s.folder)
            set(B.folderName, s.folderName)
            set(B.lastDay, s.lastDay)
            set(B.error, s.error)
            set(B.failedWeeks, s.failedWeeks)
            set(B.failedDay, s.failedDay)
            set(B.notified, s.notified)
        }
    }

    private fun readBackup(p: Preferences) = AutoBackupState(
        on = p[B.on] ?: false,
        folder = p[B.folder],
        folderName = p[B.folderName],
        lastDay = p[B.lastDay],
        error = p[B.error],
        failedWeeks = p[B.failedWeeks] ?: 0,
        failedDay = p[B.failedDay],
        notified = p[B.notified] ?: false,
    )
}

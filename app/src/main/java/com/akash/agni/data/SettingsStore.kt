package com.akash.agni.data

import android.content.Context
import android.content.SharedPreferences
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
import com.akash.agni.coach.UsualTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime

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
    /** Days before this one keep the streak rule that was valid then, see [com.akash.agni.domain.DayFacts]. */
    val rulesFromDay: Long = 0,
    val startWeightKg: Double = 80.0,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val lengthUnit: LengthUnit = LengthUnit.IN,
    /** Per-date plan changes: epoch day -> workout id, "activity:<name>" or "rest". */
    val planOverrides: Map<Long, String> = emptyMap(),
    /** The camera form check, a test feature (ui/form). */
    val cameraCheck: Boolean = false,
)

/** The gym coach's choices. Gym alerts start when you say yes; the weekly weigh-in reminder starts on. */
data class CoachSettings(
    val gymAlerts: Boolean = false,
    /** Use [myTime] also when the app has learned your usual time. */
    val useMyTime: Boolean = false,
    val myTime: LocalTime = UsualTime.DEFAULT,
    val quietFrom: LocalTime = LocalTime.of(21, 30),
    val quietTo: LocalTime = LocalTime.of(7, 0),
    val mealReminder: Boolean = false,
    val weighReminder: Boolean = true,
    /** "Want a reminder...?" was answered, so it is not asked again. */
    val offerAnswered: Boolean = false,
    /** Ids of pain reports for which "Is it better?" was answered with "Not yet". */
    val painAsked: Set<Long> = emptySet(),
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
        val rulesFrom = longPreferencesKey("rules_from_day")
        val startWeight = doublePreferencesKey("start_weight")
        val weightUnit = stringPreferencesKey("weight_unit")
        val lengthUnit = stringPreferencesKey("length_unit")
        val overrides = stringPreferencesKey("plan_overrides")
        val cameraCheck = booleanPreferencesKey("camera_check")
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
            rulesFromDay = p[K.rulesFrom] ?: d.rulesFromDay,
            startWeightKg = p[K.startWeight] ?: d.startWeightKg,
            weightUnit = p[K.weightUnit]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: d.weightUnit,
            lengthUnit = p[K.lengthUnit]?.let { runCatching { LengthUnit.valueOf(it) }.getOrNull() } ?: d.lengthUnit,
            planOverrides = p[K.overrides].orEmpty().lines().mapNotNull { line ->
                val (day, value) = line.split("=", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                day.toLongOrNull()?.let { it to value }
            }.toMap(),
            cameraCheck = p[K.cameraCheck] ?: d.cameraCheck,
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
        if (s.rulesFromDay > 0) p[K.rulesFrom] = s.rulesFromDay
        p[K.startWeight] = s.startWeightKg
        p[K.weightUnit] = s.weightUnit.name
        p[K.lengthUnit] = s.lengthUnit.name
        p[K.cameraCheck] = s.cameraCheck
        // Every change is kept: dropping old ones would turn a moved workout into a missed one.
        p[K.overrides] = s.planOverrides.entries
            .joinToString("\n") { (day, v) -> "$day=" + v.replace("\n", " ") }
    }

    /**
     * Pins the start day on first launch so streaks and the calorie bank have a fixed origin, and the first
     * day of the current rules on the first launch of the build that brought them.
     */
    suspend fun ensureStartDay() {
        store.edit { p ->
            val today = LocalDate.now().toEpochDay()
            if (p[K.startDay] == null) p[K.startDay] = today
            if (p[K.rulesFrom] == null) p[K.rulesFrom] = today
        }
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

    /** What you chose for the gym coach and the reminders. */
    val coach: Flow<CoachSettings> = store.data.map(::readCoach)

    suspend fun updateCoach(transform: (CoachSettings) -> CoachSettings) {
        store.edit { p ->
            val c = transform(readCoach(p))
            p[booleanPreferencesKey("coach_gym_alerts")] = c.gymAlerts
            p[booleanPreferencesKey("coach_use_my_time")] = c.useMyTime
            p[intPreferencesKey("coach_my_time")] = c.myTime.toSecondOfDay() / 60
            p[intPreferencesKey("coach_quiet_from")] = c.quietFrom.toSecondOfDay() / 60
            p[intPreferencesKey("coach_quiet_to")] = c.quietTo.toSecondOfDay() / 60
            p[booleanPreferencesKey("coach_meal_reminder")] = c.mealReminder
            p[booleanPreferencesKey("coach_weigh_reminder")] = c.weighReminder
            p[booleanPreferencesKey("coach_offer_answered")] = c.offerAnswered
            p[stringSetPreferencesKey("coach_pain_asked")] = c.painAsked.map { it.toString() }.toSet()
        }
    }

    private fun readCoach(p: Preferences): CoachSettings {
        val d = CoachSettings()
        fun time(key: String, default: LocalTime) =
            p[intPreferencesKey(key)]?.let { LocalTime.ofSecondOfDay(it.coerceIn(0, 1439) * 60L) } ?: default
        return CoachSettings(
            gymAlerts = p[booleanPreferencesKey("coach_gym_alerts")] ?: d.gymAlerts,
            useMyTime = p[booleanPreferencesKey("coach_use_my_time")] ?: d.useMyTime,
            myTime = time("coach_my_time", d.myTime),
            quietFrom = time("coach_quiet_from", d.quietFrom),
            quietTo = time("coach_quiet_to", d.quietTo),
            mealReminder = p[booleanPreferencesKey("coach_meal_reminder")] ?: d.mealReminder,
            weighReminder = p[booleanPreferencesKey("coach_weigh_reminder")] ?: d.weighReminder,
            offerAnswered = p[booleanPreferencesKey("coach_offer_answered")] ?: d.offerAnswered,
            painAsked = p[stringSetPreferencesKey("coach_pain_asked")].orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        )
    }

    /** The last night read from Health Connect: hours slept in the night that ended on [day], or null. */
    suspend fun rememberedSleep(day: Long): Double? {
        val p = store.data.first()
        return p[doublePreferencesKey("sleep_hours")].takeIf { p[longPreferencesKey("sleep_day")] == day }
    }

    suspend fun rememberSleep(day: Long, hours: Double) {
        store.edit {
            it[longPreferencesKey("sleep_day")] = day
            it[doublePreferencesKey("sleep_hours")] = hours
        }
    }

    /** Whether the coach speaks in the workout screens. */
    val coachVoice: Flow<Boolean> = store.data.map { it[booleanPreferencesKey(VOICE)] ?: true }

    suspend fun setCoachVoice(on: Boolean) {
        store.edit { it[booleanPreferencesKey(VOICE)] = on }
    }

    /** The switch used to live in [old], which an export did not include. Its value is taken over once. */
    suspend fun takeOverCoachVoice(old: SharedPreferences) {
        if (!old.contains("voice")) return
        val was = old.getBoolean("voice", true)
        store.edit { p -> if (p[booleanPreferencesKey(VOICE)] == null) p[booleanPreferencesKey(VOICE)] = was }
        old.edit().remove("voice").apply()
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
        private const val VOICE = "coach_voice"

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

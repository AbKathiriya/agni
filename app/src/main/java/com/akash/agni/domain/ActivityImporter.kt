package com.akash.agni.domain

import androidx.health.connect.client.records.ExerciseSessionRecord as E
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Plan
import com.akash.agni.data.Settings
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.WorkoutDao
import com.akash.agni.data.WorkoutSession
import com.akash.agni.data.XpEvent
import com.akash.agni.health.HealthConnectManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Brings workouts recorded on your Galaxy Watch / Samsung Health (via Health Connect) into Agni's history.
 *
 * - Each Health Connect session is imported once (tracked by its record id), even if you delete it here.
 * - If it is the same workout as one you ran in Agni (see [OverlapRule]), it isn't duplicated: heart
 *   rate, calories, steps and distance that the Agni workout lacks are added to it. What Agni already
 *   has stays, except calories as described in [OverlapRule.mergedKcal].
 * - It counts toward your streak and XP when it fits the day: 20+ minutes, and on strength days it has to
 *   be a strength-type session (a walk on leg day doesn't count as leg day).
 */
class ActivityImporter(
    private val db: AgniDatabase,
    private val health: HealthConnectManager,
    private val settings: SettingsStore,
) {
    private val lock = Mutex()

    /** Returns how many new sessions were added. Safe to call often. */
    suspend fun sync(): Int = lock.withLock {
        val s = settings.settings.first()
        val zone = ZoneId.systemDefault()
        val fromDay = maxOf(s.startDay, LocalDate.now().minusDays(14).toEpochDay())
        val since = LocalDate.ofEpochDay(fromDay).atStartOfDay(zone).toInstant()
        var added = 0
        val weight = db.measurements().all().first().lastOrNull { it.weightKg != null }?.weightKg ?: s.startWeightKg
        val bmr = Targets.bmr(s, weight)

        for (w in health.externalWorkouts(since, bmr)) {
            if (import(w, s, zone)) added++
        }
        added
    }

    /** Brings in one recording; true when it became a new session in the history. */
    internal suspend fun import(w: HealthConnectManager.ExternalWorkout, s: Settings, zone: ZoneId): Boolean {
        val dao = db.workouts()
        val existing = dao.byExternalId(w.id)
        if (existing != null) {
            // Fill in stats that weren't synced yet (or weren't readable) the first time.
            if (!existing.hidden && (existing.kcal == null || existing.avgHr == null) && (w.kcal != null || w.avgHr != null)) {
                dao.update(existing.copy(kcal = existing.kcal ?: w.kcal, avgHr = existing.avgHr ?: w.avgHr))
            }
            return false
        }
        val start = w.start.toEpochMilli()
        val end = w.end.toEpochMilli()
        val day = w.start.atZone(zone).toLocalDate()

        val agni = dao.sameAgniWorkout(start, end)
        if (agni != null) {
            dao.update(
                agni.copy(
                    kcal = OverlapRule.mergedKcal(agni.kcal, w.kcal, agni.startedAt, agni.endedAt, start, end),
                    avgHr = agni.avgHr ?: w.avgHr,
                    steps = agni.steps ?: w.steps,
                    distanceM = agni.distanceM ?: w.distanceM,
                )
            )
            // Marker so this watch session is never imported again.
            dao.insertSession(external(w, day.toEpochDay(), completed = false, hidden = true))
            return false
        }

        val minutes = (end - start) / 60_000
        val planned = Plan.forDate(day, s.planOverrides)
        val counts = minutes >= 20 && (planned == null || planned.cardioOnly || w.type in strengthTypes)
        dao.insertSession(external(w, day.toEpochDay(), completed = counts, hidden = false))
        if (counts) db.xp().award(XpEvent(day = day.toEpochDay(), type = "workout", xp = planned?.xp ?: 30))
        return true
    }

    /** A sport or activity you log by hand (no watch). [kcal] is the estimate shown in the dialog. */
    suspend fun logManual(date: LocalDate, name: String, minutes: Int, kcal: Double) = lock.withLock {
        val s = settings.settings.first()
        val zone = ZoneId.systemDefault()
        val end = if (date == LocalDate.now()) Instant.now() else date.atTime(19, 0).atZone(zone).toInstant()
        val start = end.minusSeconds(minutes * 60L)
        val planned = Plan.forDate(date, s.planOverrides)
        val counts = minutes >= 20 && (planned == null || planned.cardioOnly)
        db.workouts().insertSession(
            WorkoutSession(
                day = date.toEpochDay(), workoutId = "manual", title = name,
                startedAt = start.toEpochMilli(), endedAt = end.toEpochMilli(),
                kcal = kcal, completed = counts, source = "Logged by you",
            )
        )
        if (counts) db.xp().award(XpEvent(day = date.toEpochDay(), type = "workout", xp = planned?.xp ?: 30))
    }

    private fun external(w: HealthConnectManager.ExternalWorkout, day: Long, completed: Boolean, hidden: Boolean) =
        WorkoutSession(
            day = day,
            workoutId = "external",
            title = w.title?.takeIf { it.isNotBlank() } ?: typeName(w.type),
            startedAt = w.start.toEpochMilli(),
            endedAt = w.end.toEpochMilli(),
            kcal = w.kcal,
            avgHr = w.avgHr,
            completed = completed,
            source = w.app,
            externalId = w.id,
            exerciseType = w.type,
            steps = w.steps,
            distanceM = w.distanceM,
            hidden = hidden,
        )

    companion object {
        val strengthTypes = setOf(
            E.EXERCISE_TYPE_STRENGTH_TRAINING,
            E.EXERCISE_TYPE_WEIGHTLIFTING,
            E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
            E.EXERCISE_TYPE_CALISTHENICS,
            E.EXERCISE_TYPE_BOOT_CAMP,
            E.EXERCISE_TYPE_OTHER_WORKOUT,
        )

        fun typeName(type: Int): String = when (type) {
            E.EXERCISE_TYPE_WALKING -> "Walk"
            E.EXERCISE_TYPE_RUNNING -> "Run"
            E.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill run"
            E.EXERCISE_TYPE_BIKING -> "Cycling"
            E.EXERCISE_TYPE_BIKING_STATIONARY -> "Stationary bike"
            E.EXERCISE_TYPE_STRENGTH_TRAINING -> "Strength training"
            E.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
            E.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
            E.EXERCISE_TYPE_CALISTHENICS -> "Calisthenics"
            E.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
            E.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing machine"
            E.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "Stair climber"
            E.EXERCISE_TYPE_HIKING -> "Hike"
            E.EXERCISE_TYPE_SWIMMING_POOL -> "Swim"
            E.EXERCISE_TYPE_YOGA -> "Yoga"
            E.EXERCISE_TYPE_BADMINTON -> "Badminton"
            E.EXERCISE_TYPE_CRICKET -> "Cricket"
            E.EXERCISE_TYPE_TENNIS -> "Tennis"
            else -> "Workout"
        }
    }
}

/** The workout done in Agni that [start]..[end] is another recording of, or null. */
suspend fun WorkoutDao.sameAgniWorkout(start: Long, end: Long): WorkoutSession? {
    val zone = ZoneId.systemDefault()
    fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()
    // A session is filed under the day it ended, so look one day either side.
    val near = sessionsOnce(day(start) - 1, day(end) + 1).filter { it.source == "agni" }
    return OverlapRule.bestMatch(near, start, end, { it.startedAt }, { it.endedAt })
}

package com.akash.agni.domain

import androidx.room.withTransaction
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.SetLog
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import com.akash.agni.health.HealthConnectManager
import java.time.Instant
import java.time.ZoneId

/** Saves a finished workout (from the phone player or the watch): session, sets, XP and Health Connect. */
class SessionSaver(
    private val db: AgniDatabase,
    private val health: HealthConnectManager,
    private val engine: Engine,
) {
    data class Saved(val id: Long, val completed: Boolean, val avgHr: Int?, val activeKcal: Double?)

    /**
     * [avgHr] and [activeKcal] come from the watch when it measured them; anything missing is read from
     * Health Connect for the session's time range.
     */
    suspend fun save(
        workout: Workout,
        startedAt: Instant,
        end: Instant,
        sets: List<SetLog>,
        completed: Boolean,
        avgHr: Int? = null,
        activeKcal: Double? = null,
    ): Saved {
        val stats = if (avgHr == null || activeKcal == null) health.sessionStats(startedAt, end, engine.currentBmr()) else null
        val hr = avgHr ?: stats?.avgHr
        val kcal = activeKcal ?: stats?.activeKcal
        val day = end.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        var existing: WorkoutSession? = null
        val id = db.withTransaction {
            existing = db.workouts().sessionsOnce(day, day).firstOrNull { it.startedAt == startedAt.toEpochMilli() }
            existing?.id ?: db.workouts().insertSession(
                WorkoutSession(
                    day = day, workoutId = workout.id, title = workout.title,
                    startedAt = startedAt.toEpochMilli(), endedAt = end.toEpochMilli(),
                    kcal = kcal, avgHr = hr, completed = completed,
                )
            ).also { id -> db.workouts().insertSets(sets.map { it.copy(sessionId = id) }) }
        }
        existing?.let { return Saved(it.id, it.completed, it.avgHr, it.kcal) }
        if (completed) {
            engine.awardWorkout(day, workout)
            health.writeWorkout(id, workout.title, startedAt, end, workout.cardioOnly)
        }
        return Saved(id, completed, hr, kcal)
    }
}

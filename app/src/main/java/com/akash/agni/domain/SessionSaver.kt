package com.akash.agni.domain

import androidx.room.withTransaction
import com.akash.agni.coach.WelcomeAward
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.SetLog
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.player.DoneSet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The one place where a set of the player becomes a row. [SessionSaver] fills in the session id and day. */
fun DoneSet.toSetLog(): SetLog = SetLog(
    sessionId = 0, exerciseId = exerciseId, setIndex = setIndex, reps = reps, weightKg = weightKg, seconds = seconds, day = 0,
    rir = rir,
)

/** Saves a finished workout (from the phone player or the watch): session, sets, XP and Health Connect. */
class SessionSaver(
    private val db: AgniDatabase,
    private val health: HealthConnectManager,
    private val engine: Engine,
    private val welcome: WelcomeAward? = null,
) {
    /** [welcome] is the text of a welcome back bonus that this save paid. */
    data class Saved(val id: Long, val completed: Boolean, val avgHr: Int?, val activeKcal: Double?, val welcome: String? = null)

    private data class Stored(val saved: Saved, val day: Long, val fresh: WorkoutSession?)

    /**
     * Writes the session and its sets in one transaction, so a failure leaves nothing behind. Saving the same
     * start time again adds nothing and returns what is there, so callers may retry after a crash.
     *
     * XP and Health Connect come after the commit and cannot fail the save. [avgHr] and [activeKcal] come from
     * the watch when it measured them; anything missing is read from Health Connect afterwards. The session is
     * filed under the day it ended, unless [day] says otherwise (a workout resumed or saved much later).
     */
    suspend fun save(
        workout: Workout,
        startedAt: Instant,
        end: Instant,
        sets: List<SetLog>,
        completed: Boolean,
        avgHr: Int? = null,
        activeKcal: Double? = null,
        day: LocalDate? = null,
    ): Saved {
        val epochDay = (day ?: end.atZone(ZoneId.systemDefault()).toLocalDate()).toEpochDay()
        val stored = db.withTransaction {
            existing(startedAt.toEpochMilli()) ?: run {
                val row = WorkoutSession(
                    day = epochDay, workoutId = workout.id, title = workout.title,
                    startedAt = startedAt.toEpochMilli(), endedAt = end.toEpochMilli(),
                    kcal = activeKcal, avgHr = avgHr, completed = completed,
                )
                val id = db.workouts().insertSession(row)
                db.workouts().insertSets(sets.map { it.copy(sessionId = id, day = epochDay) })
                Stored(Saved(id, completed, avgHr, activeKcal), epochDay, row.copy(id = id))
            }
        }

        var saved = stored.saved
        val row = stored.fresh
        if (row != null && (saved.avgHr == null || saved.activeKcal == null)) runCatching {
            val stats = health.sessionStats(startedAt, end, engine.currentBmr())
            val hr = saved.avgHr ?: stats.avgHr
            val kcal = saved.activeKcal ?: stats.activeKcal
            if (hr != null || kcal != null) db.workouts().update(row.copy(avgHr = hr, kcal = kcal))
            saved = saved.copy(avgHr = hr, activeKcal = kcal)
        }
        // Both are safe to repeat: XP is unique per day and type, Health Connect replaces by client id.
        if (saved.completed) {
            runCatching { engine.awardWorkout(stored.day, workout) }
            saved = saved.copy(welcome = runCatching { welcome?.check(stored.day) }.getOrNull())
            runCatching { health.writeWorkout(saved.id, workout.title, startedAt, end, workout.cardioOnly) }
        }
        return saved
    }

    /** A workout already saved from Agni with this start time (deleted-and-hidden ones included). */
    private fun existing(startedAt: Long): Stored? = db.query(
        "SELECT id, day, completed, avgHr, kcal FROM workout_sessions WHERE source = 'agni' AND startedAt = ? LIMIT 1",
        arrayOf<Any>(startedAt),
    ).use { c ->
        if (!c.moveToFirst()) return null
        val saved = Saved(
            id = c.getLong(0), completed = c.getInt(2) != 0,
            avgHr = if (c.isNull(3)) null else c.getInt(3),
            activeKcal = if (c.isNull(4)) null else c.getDouble(4),
        )
        Stored(saved, c.getLong(1), null)
    }
}

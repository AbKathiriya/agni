package com.akash.agni.wear

import android.content.Context
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.SetLog
import com.akash.agni.data.SettingsStore
import com.akash.agni.domain.Engine
import com.akash.agni.domain.SessionSaver
import com.akash.agni.domain.prefillFor
import com.akash.agni.domain.sameAgniWorkout
import com.akash.agni.sync.ExerciseHint
import com.akash.agni.sync.WatchPlan
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WearCodec
import com.akash.agni.sync.WearPaths
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Phone side of the Galaxy Watch companion (see WearPaths for the protocol). Every call is best-effort:
 * with no watch paired, or no Google Play services, it quietly does nothing.
 */
class WearSync(
    private val context: Context,
    private val db: AgniDatabase,
    private val settings: SettingsStore,
    private val engine: Engine,
    private val sessions: SessionSaver,
) {
    private val importLock = Mutex()

    /** Sends today's plan, weight unit and starting weights to the watch. */
    suspend fun pushToday() {
        runCatching {
            val s = settings.settings.first()
            val today = LocalDate.now()
            val workout = Plan.forDate(today, s.planOverrides)
            val hints = mutableMapOf<String, ExerciseHint>()
            Plan.all.flatMap { it.blocks }.filter { it.kind == Kind.REPS }.distinctBy { it.exerciseId }.forEach { b ->
                val p = prefillFor(db, s.weightUnit, b)
                hints[b.exerciseId] = ExerciseHint(p.weightKg, p.hint)
            }
            val plan = WatchPlan(
                day = today.toEpochDay(),
                planValue = Plan.valueOf(workout),
                unit = s.weightUnit.name,
                doneToday = db.workouts().completedOn(today.toEpochDay()) > 0,
                hints = hints,
                sentAt = System.currentTimeMillis(),
            )
            val req = PutDataMapRequest.create(WearPaths.TODAY)
            req.dataMap.putString(WearPaths.KEY_JSON, WearCodec.encode(plan))
            Wearable.getDataClient(context).putDataItem(req.asPutDataRequest().setUrgent()).await()
        }
    }

    /** Saves a workout done on the watch. One already saved in Agni only gets the numbers it lacks. */
    suspend fun importSession(s: WatchSession): Unit = importLock.withLock {
        val minutes = (s.endedAt - s.startedAt) / 60_000.0
        val active = s.kcalTotal?.let { it - engine.currentBmr() * minutes / 1440.0 }?.takeIf { it > 0 }
        val same = db.workouts().sameAgniWorkout(s.startedAt, s.endedAt)
        if (same != null) {
            db.workouts().update(same.copy(kcal = same.kcal ?: active, avgHr = same.avgHr ?: s.avgHr))
            return@withLock
        }
        val workout = Plan.fromValue(s.planValue) ?: return@withLock
        val start = Instant.ofEpochMilli(s.startedAt)
        val end = Instant.ofEpochMilli(s.endedAt)
        val day = start.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val sets = s.sets.map {
            SetLog(
                sessionId = 0, exerciseId = it.exerciseId, setIndex = it.setIndex,
                reps = it.reps, weightKg = it.weightKg, seconds = it.seconds, day = day,
            )
        }
        val completed = sets.count { it.setIndex > 0 } * 2 >= workout.blocks.sumOf { it.sets }
        sessions.save(workout, start, end, sets, completed, s.avgHr, active)
    }
}

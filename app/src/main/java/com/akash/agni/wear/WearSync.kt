package com.akash.agni.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.room.withTransaction
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Block
import com.akash.agni.data.Guide
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.SetLog
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Engine
import com.akash.agni.domain.SessionSaver
import com.akash.agni.domain.Today
import com.akash.agni.domain.prefillFor
import com.akash.agni.domain.sameAgniWorkout
import com.akash.agni.player.timerSec
import com.akash.agni.sync.Device
import com.akash.agni.sync.ExerciseHint
import com.akash.agni.sync.LiveState
import com.akash.agni.sync.LiveSync
import com.akash.agni.sync.Pulse
import com.akash.agni.sync.WatchPlan
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WearCodec
import com.akash.agni.sync.WearPaths
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** A session data item that the watch is waiting to have saved. */
data class WaitingSession(val uri: Uri, val json: String)

/** What receiving a session does to the Data Layer. Both return false if that failed. */
interface WatchItems {
    /** Tells the watch that the workout that started at [startedAt] is saved. */
    suspend fun confirm(startedAt: Long): Boolean
    suspend fun delete(item: Uri): Boolean
}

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
    private val brain: CoachBrain = CoachBrain(db, settings, Today()),
    private val guide: () -> Guide? = { null },
) {
    private val importLock = Mutex()

    /**
     * Start times of the watch workouts already dealt with, one per line. A watch that missed our
     * confirmation sends again, and that must not bring back a workout that you have since deleted.
     */
    private val imported = File(context.filesDir, "watch-imported.txt")

    /**
     * Saves each session, then confirms it, then deletes its item. An item that can't be read or saved stays,
     * to be tried again (a newer build of this app may be able to read it). True if any was saved.
     */
    suspend fun receive(waiting: List<WaitingSession>, items: WatchItems): Boolean {
        var any = false
        for (w in waiting) {
            val session = WearCodec.decodeSession(w.json) ?: continue
            try {
                importSession(session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                continue
            }
            any = true
            if (items.confirm(session.startedAt)) items.delete(w.uri)
        }
        return any
    }

    fun dataLayer(): WatchItems = object : WatchItems {
        private val client = Wearable.getDataClient(context)

        override suspend fun confirm(startedAt: Long) = runCatching {
            val req = PutDataMapRequest.create(WearPaths.SAVED_PREFIX + startedAt)
            req.dataMap.putLong("at", System.currentTimeMillis())
            client.putDataItem(req.asPutDataRequest().setUrgent()).await()
        }.isSuccess

        override suspend fun delete(item: Uri) = runCatching { client.deleteDataItems(item).await() }.isSuccess
    }

    /** Saves the workouts that are waiting on the Data Layer, for example after a save that failed. */
    suspend fun importPending() {
        runCatching {
            val found = Wearable.getDataClient(context)
                .getDataItems(Uri.parse("wear://*" + WearPaths.SESSION_PREFIX), DataClient.FILTER_PREFIX).await()
            val waiting = try {
                found.mapNotNull { item ->
                    DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.KEY_JSON)?.let { WaitingSession(item.uri, it) }
                }
            } finally {
                found.release()
            }
            receive(waiting, dataLayer())
        }
    }

    // ---------- the running workout, on both devices (see LiveSync) ----------

    private val outgoing = Channel<LiveState>(Channel.UNLIMITED)

    /** Hands the workout's new state to [sendLive]; returns at once. */
    fun publish(state: LiveState) {
        outgoing.trySend(state)
    }

    /** Sends what [publish] gets, in order, for as long as the app runs. */
    suspend fun sendLive() {
        for (state in outgoing) {
            // The watch may have it with sets, and send them when it is back: they must not be saved then.
            if (state.discarded) importLock.withLock { remember(state.session.startedAt) }
            runCatching {
                val req = PutDataMapRequest.create(WearPaths.LIVE)
                req.dataMap.putString(WearPaths.KEY_JSON, LiveSync.encode(state))
                Wearable.getDataClient(context).putDataItem(req.asPutDataRequest().setUrgent()).await()
            }
            if (state.session.rev == 1 && !state.discarded) openOnWatch()
        }
    }

    /** Opens Agni on the watch, which then finds the workout. Without a watch in reach nothing happens. */
    private suspend fun openOnWatch() {
        runCatching {
            val watches = Wearable.getCapabilityClient(context)
                .getCapability(WearPaths.WATCH_APP, CapabilityClient.FILTER_REACHABLE).await().nodes
            val open = Intent(Intent.ACTION_VIEW, Uri.parse(WearPaths.OPEN_WORKOUT)).addCategory(Intent.CATEGORY_BROWSABLE)
            val helper = RemoteActivityHelper(context, Dispatchers.IO.asExecutor())
            watches.forEach { helper.startRemoteActivity(open, it.id) }
        }
    }

    /** The watch's state of the workout as the Data Layer has it, for when the app was not running. */
    suspend fun watchState(): LiveState? = runCatching {
        val items = Wearable.getDataClient(context).getDataItems(Uri.parse("wear://*" + WearPaths.LIVE)).await()
        try {
            items.mapNotNull { DataMapItem.fromDataItem(it).dataMap.getString(WearPaths.KEY_JSON)?.let(LiveSync::decode) }
                .filter { it.from == Device.WATCH }.maxByOrNull { it.session.startedAt }
        } finally {
            items.release()
        }
    }.getOrNull()

    /** The last pulse from the watch and when it came. */
    @Volatile private var pulse: Pair<Pulse, Long>? = null

    /** The heart rate that the watch measures right now, or null when it sends none. */
    fun liveHeartRate(): Int? =
        pulse?.takeIf { SystemClock.elapsedRealtime() - it.second < PULSE_FRESH_MS }?.first?.bpm

    private val pulseListener = MessageClient.OnMessageReceivedListener { event ->
        if (event.path == WearPaths.PULSE) Pulse.decode(event.data)?.let { pulse = it to SystemClock.elapsedRealtime() }
    }

    /** Listen only while the player is on the screen. */
    fun listenForPulse(on: Boolean) {
        runCatching {
            val client = Wearable.getMessageClient(context)
            if (on) client.addListener(pulseListener) else client.removeListener(pulseListener)
        }
    }

    /** When the workout that the watch is recording now started, or null. */
    suspend fun runningSince(): Long? = runCatching {
        val items = Wearable.getDataClient(context).getDataItems(Uri.parse("wear://*" + WearPaths.RUNNING)).await()
        try {
            items.map { DataMapItem.fromDataItem(it).dataMap.getLong(WearPaths.KEY_STARTED) }.maxOrNull()
        } finally {
            items.release()
        }
    }.getOrNull()

    /**
     * Sends today's workout as the coach advises it, weight unit and starting weights to the watch. This runs at
     * each app start, so waiting watch workouts are saved here too.
     */
    suspend fun pushToday() {
        importPending()
        runCatching {
            val req = PutDataMapRequest.create(WearPaths.TODAY)
            req.dataMap.putString(WearPaths.KEY_JSON, WearCodec.encode(todayPlan()))
            Wearable.getDataClient(context).putDataItem(req.asPutDataRequest().setUrgent()).await()
        }
    }

    /** What the watch gets: the same workout that the phone shows, with hints for every move and its swaps. */
    suspend fun todayPlan(): WatchPlan {
        val s = settings.settings.first()
        val now = brain.plan.first()
        val planValue = now.advice.planValue
        val planned = Plan.fromValue(planValue)
        val workout = brain.workoutFor(planValue)
        val hints = mutableMapOf<String, ExerciseHint>()
        suspend fun hint(b: Block, of: Workout?, planExercise: String) {
            val p = prefillFor(db, s.weightUnit, b, now.week, of, guide()?.exercises?.get(b.exerciseId)?.startLb, planExercise, now.advice.ease)
            hints[b.exerciseId] = ExerciseHint(p.weightKg, p.hint)
        }
        suspend fun hintAll(w: Workout, blocks: List<Block>) {
            for (b in blocks.filter { it.kind == Kind.REPS }) {
                for (id in listOf(b.exerciseId) + b.swaps) hint(b.copy(exerciseId = id, swaps = emptyList()), w, b.exerciseId)
            }
        }
        // Every workout can be started on the watch; today's advised blocks come last and win.
        Plan.all.forEach { hintAll(it, it.blocks) }
        if (workout != null) hintAll(planned ?: workout, workout.blocks)
        return WatchPlan(
            day = now.date.toEpochDay(),
            planValue = planValue,
            unit = s.weightUnit.name,
            doneToday = db.workouts().completedOn(now.date.toEpochDay()) > 0,
            hints = hints,
            sentAt = System.currentTimeMillis(),
            blocks = workout?.blocks?.takeIf { it != planned?.blocks },
        )
    }

    /**
     * Saves a workout done on the watch, once. Returning normally means that the watch can forget it; a
     * failed save throws. One that is already saved in Agni only gets what it lacks: you ran the phone and
     * the watch together, or an earlier delivery was not confirmed.
     */
    suspend fun importSession(s: WatchSession): Unit = importLock.withLock {
        val id = s.startedAt.toString()
        if (imported.isFile && id in imported.readLines()) return@withLock
        val minutes = (s.endedAt - s.startedAt) / 60_000.0
        val active = s.kcalTotal?.let { it - engine.currentBmr() * minutes / 1440.0 }?.takeIf { it > 0 }
        val same = db.workouts().sameAgniWorkout(s.startedAt, s.endedAt)
        when {
            same == null -> save(s, active)
            s.sets.count { it.setIndex > 0 } > db.workouts().realSetCount(same.id) -> takeSets(same, s, active)
            // Both showed this one workout: the watch measured it, the phone only had what Health Connect knew by then.
            same.startedAt == s.startedAt -> db.workouts().update(same.copy(kcal = active ?: same.kcal, avgHr = s.avgHr ?: same.avgHr))
            else -> db.workouts().update(same.copy(kcal = same.kcal ?: active, avgHr = same.avgHr ?: s.avgHr))
        }
        remember(s.startedAt)
    }

    private fun remember(startedAt: Long) = imported.appendText("$startedAt\n")

    /** You logged one set on the phone and did the rest on the watch: the watch's sets are the workout. */
    private suspend fun takeSets(same: WorkoutSession, s: WatchSession, active: Double?) {
        val workout = workoutOf(s)
        val completed = same.completed || isCompleted(workout, s)
        db.withTransaction {
            db.workouts().deleteSets(same.id)
            db.workouts().insertSets(setLogs(s, same.day).map { it.copy(sessionId = same.id) })
            db.workouts().update(
                same.copy(
                    workoutId = workout.id, title = workout.title, completed = completed,
                    startedAt = minOf(same.startedAt, s.startedAt), endedAt = maxOf(same.endedAt, s.endedAt),
                    kcal = listOfNotNull(active, same.kcal).maxOrNull(), avgHr = s.avgHr ?: same.avgHr,
                )
            )
        }
        if (completed) engine.awardWorkout(same.day, workout)
    }

    private fun setLogs(s: WatchSession, day: Long) = s.sets.map {
        SetLog(
            sessionId = 0, exerciseId = it.exerciseId, setIndex = it.setIndex,
            reps = it.reps, weightKg = it.weightKg, seconds = it.seconds, day = day, rir = it.rir,
        )
    }

    private suspend fun save(s: WatchSession, active: Double?) {
        val workout = workoutOf(s)
        val start = Instant.ofEpochMilli(s.startedAt)
        val end = Instant.ofEpochMilli(s.endedAt)
        val day = start.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        sessions.save(workout, start, end, setLogs(s, day), completed = isCompleted(workout, s), avgHr = s.avgHr, activeKcal = active)
    }

    /** The workout as it was done. One that this build doesn't know is kept under its own id, without XP. */
    private fun workoutOf(s: WatchSession): Workout {
        val known = Plan.fromValue(s.planValue)
        val workout = known ?: Workout(s.planValue, s.title ?: "Watch workout", 0, 0, emptyList())
        val blocks = s.blocks?.takeIf { it.isNotEmpty() } ?: workout.blocks
        return workout.copy(blocks = blocks)
    }

    /** The same rule as the players: half of the cardio time, or half of the real sets. */
    private fun isCompleted(workout: Workout, s: WatchSession): Boolean =
        if (workout.cardioOnly) {
            val done = s.sets.sumOf { it.seconds }
            done > 0 && done * 2 >= workout.blocks.sumOf { it.sets * it.timerSec }
        } else {
            val done = s.sets.count { it.setIndex > 0 }
            done > 0 && done * 2 >= workout.blocks.sumOf { it.sets }
        }

    private companion object {
        const val PULSE_FRESH_MS = 15_000L
    }
}

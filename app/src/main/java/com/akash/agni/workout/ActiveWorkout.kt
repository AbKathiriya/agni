package com.akash.agni.workout

import com.akash.agni.coach.RepAim
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.domain.Prefill
import com.akash.agni.domain.SessionSaver
import com.akash.agni.domain.prefillFor
import com.akash.agni.domain.toSetLog
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionCodec
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SessionStore
import com.akash.agni.player.SetStart
import com.akash.agni.player.stepped
import com.akash.agni.player.warmupWeightKg
import com.akash.agni.sync.Device
import com.akash.agni.sync.EndedWorkouts
import com.akash.agni.sync.LiveState
import com.akash.agni.sync.LiveSync
import com.akash.agni.sync.LiveSync.Decision
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the summary screen shows. */
data class Summary(
    val minutes: Int, val sets: Int, val xp: Int, val avgHr: Int?, val kcal: Int?, val completed: Boolean,
    /** "Good to have you back. +25 XP for showing up." when this workout earned that bonus. */
    val welcome: String? = null,
)

/** How the last workout ended. [summary] is null while saving, if the save [failed], or if there was nothing to save. */
data class Finished(val startedAt: Long, val summary: Summary? = null, val failed: Boolean = false, val nothing: Boolean = false)

/**
 * The one running workout of the app. It lives as long as the process, so leaving the player, rotating or
 * going back changes nothing; every change is written to the session file first, so a killed process, an
 * update or a restart continues where you were. The player, Today and the notification only observe
 * [session] and call these actions.
 *
 * [session] is not null as long as the file holds a workout. Its phase is DONE while it is being saved (or
 * after a save failed); the file is removed only after the database commit.
 *
 * The watch can show and change the same workout: every change here goes to [publish], and [receive] takes the
 * watch's changes (see LiveSync for which one wins).
 *
 * Writes are synchronous on the caller's thread on purpose: a set must be on disk before the screen shows it.
 */
class ActiveWorkout(
    private val store: SessionStore,
    private val db: AgniDatabase,
    private val unit: Flow<WeightUnit>,
    private val saver: SessionSaver,
    private val alerts: WorkoutAlerts,
    private val scope: CoroutineScope,
    private val afterSave: suspend () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    /** A block's start values: unit, block, the workout's plan value, and the plan's exercise if it is a swap. */
    private val prefill: suspend (WeightUnit, Block, String, String) -> Prefill = { u, b, _, _ -> prefillFor(db, u, b) },
    private val ended: EndedWorkouts? = null,
    /** Sends the new state to the watch; must return at once. */
    private val publish: (LiveState) -> Unit = {},
) {
    sealed interface Opened {
        data class Running(val startedAt: Long) : Opened
        /** A different workout with logged sets is running, or an earlier one could not be saved. */
        data class Busy(val title: String, val saveFailed: Boolean) : Opened
    }

    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _finished = MutableStateFlow<Finished?>(null)
    val finished: StateFlow<Finished?> = _finished.asStateFlow()

    private val prefills = ConcurrentHashMap<String, Prefill>()
    @Volatile private var weightUnit = WeightUnit.LB
    @Volatile private var visible = false
    private var saveJob: Job? = null

    /** The last change came from the watch: you train there now, and this screen only follows. */
    private val _following = MutableStateFlow(false)
    val following: StateFlow<Boolean> = _following.asStateFlow()
    private val opening = Mutex()

    /** Finishes when the stored workout has been read back into memory with all it needs. */
    private val restored: Job

    init {
        val stored = store.load()
        _session.value = stored
        restored = scope.launch {
            weightUnit = unit.first()
            if (stored == null) salvage() else loadPrefills(stored.blocks, stored.planValue)
        }
        scope.launch { unit.collect { weightUnit = it } }
        checkAge()
    }

    // ---------- start ----------

    /** Resumes [workout] if it is the one running, else starts it. */
    suspend fun open(workout: Workout): Opened = opening.withLock {
        restored.join()
        checkAge()
        saveJob?.join()
        _session.value?.let { current ->
            if (current.phase == Phase.DONE) {
                save(current)?.join()
                _session.value?.let { return Opened.Busy(it.title, saveFailed = true) }
            } else if (workoutOf(current).id == workout.id) {
                return Opened.Running(current.startedAt)
            } else if (SessionEngine.finish(current, now()).setsDone > 0) { // counts a walk that is still running
                return Opened.Busy(current.title, saveFailed = false)
            } else {
                discard()
            }
        }
        weightUnit = unit.first()
        loadPrefills(workout.blocks, Plan.valueOf(workout))
        val fresh = SessionEngine.start(workout, Plan.valueOf(workout), now(), ::startFor)
        synchronized(this) {
            alerts.watchShowsIt = false
            _following.value = false
            apply(fresh, lastReps = false)
        }
        Opened.Running(fresh.startedAt)
    }

    /** The watch's state of the workout. True if this started a workout here that was not running before. */
    suspend fun receive(remote: LiveState): Boolean = opening.withLock {
        restored.join()
        if (_session.value?.phase == Phase.DONE) saveJob?.join()
        if (decide(remote) == Decision.REPLACE) {
            // Saved first. If that fails it stays here, and the new one is not taken.
            finish()
            saveJob?.join()
        }
        val started = synchronized(this) {
            when (decide(remote)) {
                Decision.TAKE -> take(remote.session)
                Decision.DROP -> {
                    drop(remote.session.startedAt)
                    false
                }
                Decision.KEEP, Decision.REPLACE -> {
                    if (_session.value?.startedAt == remote.session.startedAt) alerts.watchShowsIt = !remote.discarded
                    false
                }
            }
        }
        if (started) loadPrefills(remote.session.blocks, remote.session.planValue)
        started
    }

    private fun decide(remote: LiveState) =
        LiveSync.decide(_session.value, remote, now()) { ended?.contains(it) == true }

    /** Must hold the lock. */
    private fun take(remote: Session): Boolean {
        val old = _session.value
        val s = LiveSync.adopt(old, remote)
        alerts.watchShowsIt = true
        _following.value = true
        keep(s)
        // Its timer may have ended while it was on its way.
        tick()
        return old?.startedAt != s.startedAt
    }

    // ---------- actions ----------

    fun completeSet() = act { SessionEngine.completeSet(it, now()) }
    fun rateLast(rir: Int?) = act { SessionEngine.rateLast(it, rir) }
    fun addReps(delta: Int) = act { SessionEngine.setReps(it, it.reps + delta) }
    /** One dumbbell or plate step up (+1) or down (-1) in your unit. */
    fun stepWeight(direction: Int) = act { SessionEngine.setWeight(it, weightUnit.stepped(it.weightKg, direction)) }
    fun togglePause() = act { SessionEngine.togglePause(it, now()) }
    fun skipRest() = act { SessionEngine.skipRest(it, now()) }
    fun addRest(seconds: Int) = act { SessionEngine.addRest(it, seconds, now()) }
    fun skipExercise() = act { SessionEngine.skipExercise(it, now()) }
    fun previousExercise() = act { SessionEngine.previousExercise(it, now()) }
    /** No last-time reps here: undo gives back exactly what you had entered. */
    fun undoLastSet() = act(lastReps = false) { SessionEngine.undoLastSet(it, now()) }
    /** Keeps what was done. With nothing done, nothing is saved. */
    fun finish() = act { SessionEngine.finish(it, now()) }

    /** Another exercise from the shown block's swaps, with its own weight from your history. */
    suspend fun swap(exerciseId: String) {
        val session = _session.value ?: return
        val block = session.shownBlock
        load(block.copy(exerciseId = exerciseId, swaps = emptyList()), session.planValue, block.exerciseId)
        act { SessionEngine.swapExercise(it, exerciseId, ::startFor, now()) }
    }

    /**
     * Something hurts: [exerciseId] takes the place of the shown exercise although it is not one of its swaps.
     * The hurting one and the others in [avoid] leave the swap list, so that they are not offered again.
     */
    suspend fun replaceForPain(exerciseId: String, avoid: Set<String>) {
        val session = _session.value ?: return
        val block = session.shownBlock
        load(block.copy(exerciseId = exerciseId, swaps = emptyList()), session.planValue, block.exerciseId)
        act { s ->
            val index = s.shownBlockIndex
            val old = s.blocks[index]
            val offered = old.copy(swaps = (old.swaps - exerciseId) + exerciseId)
            val swapped = SessionEngine.swapExercise(
                s.copy(blocks = s.blocks.mapIndexed { i, b -> if (i == index) offered else b }), exerciseId, ::startFor, now(),
            )
            val safe = swapped.blocks[index].let { b -> b.copy(swaps = b.swaps.filter { it != old.exerciseId && it !in avoid }) }
            swapped.copy(blocks = swapped.blocks.mapIndexed { i, b -> if (i == index) safe else b })
        }
    }

    /** Throws the workout away: nothing is saved. */
    @Synchronized
    fun discard() {
        val s = _session.value ?: return
        if (s.phase == Phase.DONE && saveJob?.isActive == true) return
        // A failed save that is given up: the watch has it as ended already.
        if (s.phase != Phase.DONE) publish(LiveState(Device.PHONE, s.copy(rev = s.rev + 1), discarded = true))
        drop(s.startedAt)
    }

    /** Must hold the lock. */
    private fun drop(startedAt: Long) {
        ended?.add(startedAt)
        store.clear()
        _session.value = null
        refreshAlerts()
    }

    fun retrySave() {
        _session.value?.takeIf { it.phase == Phase.DONE }?.let(::save)
    }

    suspend fun awaitSave() {
        restored.join()
        saveJob?.join()
    }

    // ---------- time ----------

    /** Moves the timers on and gives the cues that are due. Call often while visible, and when the alarm fires. */
    @Synchronized
    fun tick() {
        val s = _session.value ?: return
        if (s.phase == Phase.DONE) return
        val step = SessionEngine.advance(s, now())
        if (step.session != s) apply(step.session, auto = true)
        alerts.cue(step.cues, step.session, visible, weightUnit)
    }

    /** The alarm fired: advance, and arm the next one even if nothing changed (an early or unneeded alarm). */
    @Synchronized
    fun onAlarm() {
        tick()
        refreshAlerts()
    }

    /** The app came to the screen or left it. The notification is shown only while the app is not visible. */
    fun setVisible(value: Boolean) {
        synchronized(this) { visible = value }
        if (value) {
            alerts.clearAlert()
            checkAge()
            tick()
        }
        synchronized(this) { refreshAlerts() }
    }

    /** A workout started more than 12 hours ago is saved as it is, on the day it started, instead of resumed. */
    @Synchronized
    fun checkAge() {
        val s = _session.value ?: return
        if (s.phase == Phase.DONE) {
            save(s)
        } else if (isOld(s)) {
            apply(SessionEngine.finish(s, now()))
        }
    }

    // ---------- inside ----------

    @Synchronized
    private fun act(lastReps: Boolean = true, change: (Session) -> Session) {
        val s = _session.value ?: return
        if (s.phase == Phase.DONE) return
        val new = change(s)
        if (new != s) {
            _following.value = false
            apply(new, lastReps)
        }
        alerts.clearAlert()
    }

    /** Must hold the lock. */
    private fun apply(new: Session, lastReps: Boolean = true, auto: Boolean = false) {
        val old = _session.value
        val s = LiveSync.stamp(old, if (lastReps) withLastReps(old, new) else new, auto)
        if (old == null || !LiveSync.same(old, s)) {
            publish(LiveState(Device.PHONE, s, discarded = s.phase == Phase.DONE && s.setsDone == 0))
        }
        keep(s)
    }

    /** Stores and shows [s], and saves it when it is over. Must hold the lock. */
    private fun keep(s: Session) {
        if (s.phase == Phase.DONE) ended?.add(s.startedAt)
        if (s.phase == Phase.DONE && s.setsDone == 0) {
            store.clear()
            _session.value = null
            _finished.value = Finished(s.startedAt, nothing = true)
        } else {
            store.save(s)
            _session.value = s
            if (s.phase == Phase.DONE) save(s)
        }
        refreshAlerts()
    }

    /**
     * The engine fills a new set with what you did in the set before. When you have done this exercise before,
     * fill in the reps of that set number last time instead, as long as the weight is the suggested one.
     */
    private fun withLastReps(old: Session?, new: Session): Session {
        if (old == null || new.phase == Phase.DONE || target(old) == target(new)) return new
        val (index, set, exerciseId) = target(new)
        if (set < 1 || new.sets.any { it.blockIndex == index && it.setIndex == set }) return new
        val p = prefills[exerciseId] ?: return new
        if (p.reps.size < 2 || Math.abs(new.weightKg - p.weightKg) > 0.01) return new
        return SessionEngine.setReps(new, p.repsFor(set))
    }

    private fun target(s: Session) =
        Triple(s.shownBlockIndex, if (s.phase == Phase.REST) s.nextSet else s.set, s.shownBlock.exerciseId)

    private fun startFor(b: Block): SetStart {
        if (b.kind != Kind.REPS) return SetStart()
        val p = prefills[b.exerciseId] ?: return SetStart()
        return SetStart(reps = p.repsFor(1), weightKg = p.weightKg, warmupWeightKg = weightUnit.warmupWeightKg(p.weightKg))
    }

    /** Also for the swaps, so that the reps are there after a swap without waiting. */
    private suspend fun loadPrefills(blocks: List<Block>, planValue: String) {
        for (b in blocks) {
            if (b.kind != Kind.REPS) continue
            for (id in listOf(b.exerciseId) + b.swaps) {
                load(b.copy(exerciseId = id, swaps = emptyList()), planValue, b.exerciseId)
            }
        }
    }

    /** Why this weight is suggested and the rep goal, as the coach sees it this week. */
    suspend fun coachingFor(block: Block): RepAim.Coaching? {
        restored.join()
        return prefills[block.exerciseId]?.coaching
    }

    private suspend fun load(block: Block, planValue: String, planExercise: String) {
        prefills[block.exerciseId] = prefill(weightUnit, block, planValue, planExercise)
    }

    private fun refreshAlerts() {
        val s = _session.value?.takeIf { it.phase != Phase.DONE }
        alerts.schedule(s, now())
        alerts.showOngoing(s.takeUnless { visible }, now(), weightUnit)
    }

    private fun isOld(s: Session) = now() - s.startedAt > OLD_AFTER_MS

    private fun workoutOf(s: Session): Workout {
        val plan = Plan.fromValue(s.planValue)
            ?: Workout(s.planValue, s.title, 0, 0, s.blocks, cardioOnly = s.cardioOnly)
        return plan.copy(title = s.title, blocks = s.blocks)
    }

    @Synchronized
    private fun save(s: Session): Job? {
        saveJob?.takeIf { it.isActive }?.let { return it }
        val workout = workoutOf(s)
        val end = s.endedAt ?: now()
        val day = if (isOld(s)) Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).toLocalDate() else null
        _finished.value = Finished(s.startedAt)
        return scope.launch {
            runCatching {
                saver.save(
                    workout, Instant.ofEpochMilli(s.startedAt), Instant.ofEpochMilli(end), s.sets.map { it.toSetLog() },
                    completed = SessionEngine.isCompleted(s), day = day,
                )
            }.onSuccess { saved ->
                synchronized(this@ActiveWorkout) {
                    if (_session.value?.startedAt == s.startedAt) {
                        store.clear()
                        _session.value = null
                    }
                    val summary = Summary(
                        minutes = SessionEngine.elapsedSec(s, end) / 60, sets = s.setsDone,
                        xp = if (saved.completed) workout.xp else 0, avgHr = saved.avgHr,
                        kcal = saved.activeKcal?.toInt(), completed = saved.completed, welcome = saved.welcome,
                    )
                    _finished.value = Finished(s.startedAt, summary)
                }
                runCatching { afterSave() }
            }.onFailure {
                _finished.value = Finished(s.startedAt, failed = true)
            }
        }.also { saveJob = it }
    }

    /** A stored workout that cannot be resumed (say, an exercise this build lacks): save its sets, then let it go. */
    private suspend fun salvage() {
        val (header, done) = store.loadRaw()?.let(SessionCodec::salvageSets) ?: return
        if (done.any { it.setIndex > 0 }) {
            val workout = Plan.fromValue(header.planValue)
                ?: Workout(header.planValue, header.title, 0, 0, emptyList(), cardioOnly = header.cardioOnly)
            val started = Instant.ofEpochMilli(header.startedAt)
            val end = header.endedAt ?: done.maxOf { it.at }.coerceAtLeast(header.startedAt)
            val planned = workout.blocks.sumOf { it.sets }
            saver.save(
                workout.copy(title = header.title), started, Instant.ofEpochMilli(end), done.map { it.toSetLog() },
                completed = planned > 0 && done.count { it.setIndex > 0 } * 2 >= planned,
                day = started.atZone(ZoneId.systemDefault()).toLocalDate(),
            )
        }
        // clear() removes a running workout first, so leave the old file for later if one has started.
        synchronized(this) { if (_session.value == null) store.clear() }
    }

    private companion object {
        const val OLD_AFTER_MS = 12 * 60 * 60_000L
    }
}

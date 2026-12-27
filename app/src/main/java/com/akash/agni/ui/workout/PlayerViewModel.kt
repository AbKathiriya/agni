package com.akash.agni.ui.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.coach.RepAim
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.Workout
import com.akash.agni.domain.PainLog
import com.akash.agni.player.Phase
import com.akash.agni.ui.player.Moment
import com.akash.agni.ui.player.Past
import com.akash.agni.ui.player.DoneUi
import com.akash.agni.ui.player.Result
import com.akash.agni.ui.player.doneUi
import com.akash.agni.ui.player.needsLearn
import java.time.LocalDate
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.SetLog
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.workout.ActiveWorkout
import com.akash.agni.workout.Summary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    /** The running workout; null while it loads and after it ended. */
    val session: Session? = null,
    val secondsLeft: Int = 0,
    val elapsedSec: Int = 0,
    /** Interval blocks: hard or easy now, and seconds until that changes. */
    val hard: Boolean = false,
    val partSecondsLeft: Int = 0,
    /** Why this weight is suggested, and the rep goal. */
    val coaching: RepAim.Coaching? = null,
    val heartRate: Int? = null,
    val done: Boolean = false,
    val summary: Summary? = null,
    val saveFailed: Boolean = false,
    /** Set when a different workout is in the way. */
    val otherWorkout: String? = null,
    /** There is nothing to show: leave the screen. */
    val gone: Boolean = false,
    /** It ended with nothing logged, so there is nothing to save. */
    val nothing: Boolean = false,
    /** Every move of the workout loads an area that hurts, so it is not started. */
    val unsafe: Boolean = false,
    /** Every set done before this workout; null while it loads. */
    val history: List<Past>? = null,
    /** Set when "How to do it" should be on screen; [learnAuto] when the player opened it itself. */
    val learn: Boolean = false,
    val learnAuto: Boolean = false,
    val pain: Set<String> = emptySet(),
    /** The finished screen, once the workout is saved. */
    val result: DoneUi? = null,
    val title: String = "",
    val planValue: String = "",
)

/** The state as the screen functions read it; null when no workout is shown. */
fun PlayerState.moment(unit: WeightUnit): Moment? {
    val s = session?.takeIf { it.phase != Phase.DONE } ?: return null
    return Moment(s, secondsLeft, partSecondsLeft, hard, unit, history.orEmpty(), coaching, heartRate, pain)
}

/** A thin view of [ActiveWorkout], which owns the workout; clearing this changes nothing. */
class PlayerViewModel(
    private val active: ActiveWorkout,
    private val db: AgniDatabase,
    private val saved: SavedStateHandle,
    weightUnit: Flow<WeightUnit>,
    private val heartRate: suspend () -> Int?,
    private val planValue: String,
    private val now: () -> Long = System::currentTimeMillis,
    /** The coach's workout for this plan value, with its changes of today. Null = nothing in it is safe now. */
    private val loadWorkout: suspend (String) -> Workout? = { Plan.fromValue(it) },
    private val pain: PainLog = PainLog(db),
    private val overrides: suspend () -> Map<Long, String> = { emptyMap() },
    /** The pulse that the watch measures right now; null when it sends none. */
    private val liveHeartRate: () -> Int? = { null },
) : ViewModel() {

    /** The workout that was asked for, once loaded. */
    private var workout: Workout? = null

    val unit = weightUnit.stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.LB)

    private val _state = MutableStateFlow(PlayerState())
    val state = _state.asStateFlow()

    /** Start time of the workout this screen shows; kept so that a restored screen does not start a new one. */
    private var startedAt: Long? = saved[KEY]

    /** The last workout seen, for the finished screen after it left [ActiveWorkout]. */
    private var lastPlanValue: String = saved[PLAN] ?: planValue

    /** Exercises whose "How to do it" you closed, as block index and exercise. */
    private val learned: MutableSet<String> = saved.get<ArrayList<String>>(SEEN).orEmpty().toMutableSet()
    private var learnOpen = false
    private var holds = 0
    /** Kept over a process death: a pause that the app made must not come back as yours. */
    private var held: Boolean
        get() = saved[HELD] ?: false
        set(value) { saved[HELD] = value }
    private var resultAsked = false

    init {
        val restored = startedAt
        // The process died while a panel held the timer. The panel holds it again if it is still open.
        if (held) {
            held = false
            if (active.session.value?.let { it.startedAt == restored && it.isPaused } == true) active.togglePause()
        }
        viewModelScope.launch {
            combine(active.session, active.finished) { s, f -> s to f }.collect { refresh() }
        }
        viewModelScope.launch {
            if (restored == null) {
                open()
            } else if (active.session.value?.startedAt != restored && active.finished.value?.startedAt != restored) {
                _state.update { it.copy(gone = true) }
            } else {
                loadHistory()
            }
        }
        viewModelScope.launch {
            pain.areas.collect { areas -> _state.update { it.copy(pain = areas) } }
        }
        viewModelScope.launch {
            combine(state, unit) { s, u -> s.session?.shownBlock to u }.distinctUntilChanged().collect { (block, _) ->
                val coaching = block?.takeIf { it.kind == Kind.REPS }?.let { active.coachingFor(it) }
                _state.update { it.copy(coaching = coaching) }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val bpm = heartRate()
                _state.update { it.copy(heartRate = liveHeartRate() ?: bpm) }
                delay(30_000)
            }
        }
    }

    private suspend fun open() {
        val planned = Plan.fromValue(planValue)
        // One that already runs (say, from the watch) is shown as it is, whatever the coach thinks of it now.
        val running = active.session.value?.takeIf { it.phase != Phase.DONE && it.planValue == planValue }
        val asked = if (running != null && planned != null) planned else loadWorkout(planValue)
        if (asked == null) {
            _state.update { if (planned == null) it.copy(gone = true) else it.copy(unsafe = true, title = planned.title, planValue = planValue) }
            return
        }
        workout = asked
        _state.update { it.copy(title = asked.title, planValue = planValue) }
        when (val opened = active.open(asked)) {
            is ActiveWorkout.Opened.Running -> {
                startedAt = opened.startedAt
                saved[KEY] = opened.startedAt
                _state.update { it.copy(otherWorkout = null) }
                loadHistory()
            }
            is ActiveWorkout.Opened.Busy -> _state.update { it.copy(otherWorkout = opened.title, saveFailed = opened.saveFailed) }
        }
    }

    /** Saves what was done in the other workout (or tries again), then starts this one. */
    fun saveOtherAndStart() = viewModelScope.launch {
        active.finish()
        active.awaitSave()
        open()
    }

    /** Read once, before this workout adds its own sets. */
    private suspend fun loadHistory() {
        val since = startedAt
        val today = db.workouts().sessionsOnce(0, Long.MAX_VALUE).filter { it.startedAt == since }.map { it.id }.toSet()
        val history = db.workouts().sets(0, Long.MAX_VALUE).first().filter { it.sessionId !in today }.map { it.past() }
        _state.update { it.copy(history = history) }
        refresh()
    }

    private fun SetLog.past() = Past(exerciseId, day, setIndex, reps, weightKg, seconds, rir)

    private fun key(s: Session) = "${s.shownBlockIndex}:${s.shownBlock.exerciseId}"

    /** Before the first set of an exercise that you hardly know, or when you ask. */
    private fun autoLearn(s: Session, history: List<Past>): Boolean =
        // Not while you train with the watch: it would hide the progress, and stop the timer on both.
        !active.following.value && s.phase == Phase.WORK && s.set <= 1 && key(s) !in learned &&
            s.sets.none { it.blockIndex == s.blockIndex && it.exerciseId == s.block.exerciseId } &&
            needsLearn(history, s.block.exerciseId)

    private fun refresh() {
        val id = startedAt ?: return
        val s = active.session.value?.takeIf { it.startedAt == id }
        val finished = active.finished.value?.takeIf { it.startedAt == id }
        val t = now()
        if (s != null) {
            lastPlanValue = s.planValue
            saved[PLAN] = s.planValue
        }
        val history = _state.value.history
        val auto = s != null && history != null && autoLearn(s, history)
        _state.update {
            val done = finished != null
            it.copy(
                session = if (done) null else s,
                secondsLeft = s?.let { x -> SessionEngine.secondsLeft(x, t) } ?: 0,
                elapsedSec = s?.let { x -> SessionEngine.elapsedSec(x, t) } ?: 0,
                hard = s != null && SessionEngine.isHard(s, t),
                partSecondsLeft = s?.let { x -> SessionEngine.partSecondsLeft(x, t) } ?: 0,
                done = done,
                summary = finished?.summary,
                saveFailed = finished?.failed == true,
                // Discarded elsewhere (Today, or a start of another workout).
                gone = !done && s == null,
                nothing = finished?.nothing == true,
                learn = auto || (learnOpen && s != null),
                learnAuto = auto,
                title = s?.title ?: it.title,
                planValue = lastPlanValue,
            )
        }
        val summary = finished?.summary
        if (summary != null && !resultAsked) {
            resultAsked = true
            viewModelScope.launch {
                val result = readResult(id, Result(summary.minutes, summary.sets, summary.xp, summary.avgHr, summary.completed, summary.welcome, summary.kcal))
                _state.update { it.copy(result = result) }
            }
        }
    }

    /** What the finished screen says, from the database: the saved workout against what came before it. */
    private suspend fun readResult(started: Long, result: Result): DoneUi {
        val sessions = db.workouts().sessionsOnce(0, Long.MAX_VALUE)
        val mine = sessions.firstOrNull { it.startedAt == started }
        val sets = db.workouts().sets(0, Long.MAX_VALUE).first()
        val (today, earlier) = sets.partition { it.sessionId == mine?.id }
        val date = mine?.let { LocalDate.ofEpochDay(it.day) } ?: LocalDate.now()
        return doneUi(
            planValue = lastPlanValue,
            result = result,
            todaySets = today.map { it.past() },
            earlier = earlier.map { it.past() },
            unit = unit.value,
            today = date,
            done = sessions.filter { it.completed }.map { LocalDate.ofEpochDay(it.day) }.toSet(),
            first = sessions.minOfOrNull { it.day }?.let(LocalDate::ofEpochDay),
            overrides = overrides(),
        )
    }

    fun openLearn() {
        learnOpen = true
        refresh()
    }

    /** "Start sets" or "Back": the exercise on screen counts as explained for this workout. */
    fun closeLearn() {
        active.session.value?.let {
            learned += key(it)
            saved[SEEN] = ArrayList(learned)
        }
        learnOpen = false
        refresh()
    }

    /**
     * Stops a running timer while you read (how to do it, what hurts, the menu), and only that: a workout
     * that you paused yourself stays paused. Every [hold] needs one [release].
     */
    fun hold() {
        if (holds++ > 0) return
        val s = active.session.value ?: return
        held = !s.isPaused && s.phaseEndsAt != null
        if (held) active.togglePause()
    }

    fun release() {
        if (holds == 0 || --holds > 0) return
        if (held && active.session.value?.isPaused == true) active.togglePause()
        held = false
    }

    /** The running timer is stopped by an open panel, not by you. */
    val isHeld: Boolean get() = held

    /** "Pause" or "Resume" in the menu, while the menu itself holds the timer. */
    fun pauseFromMenu() {
        if (held) held = false else active.togglePause()
    }

    fun reportPain(area: String, exerciseId: String) = viewModelScope.launch { pain.report(area, exerciseId) }
    fun clearPain(area: String) = viewModelScope.launch { pain.clear(area) }
    fun replaceForPain(exerciseId: String, avoid: Set<String>) = viewModelScope.launch {
        active.replaceForPain(exerciseId, avoid)
    }

    /** Called about four times a second, only while the screen is visible. */
    fun tick() {
        active.tick()
        refresh()
        liveHeartRate()?.let { bpm -> _state.update { it.copy(heartRate = bpm) } }
    }

    val block: Block? get() = state.value.session?.shownBlock

    fun completeSet() = active.completeSet()
    fun rateLast(rir: Int) = active.rateLast(rir)
    fun setReps(delta: Int) = active.addReps(delta)
    fun stepWeight(direction: Int) = active.stepWeight(direction)
    fun togglePause() = active.togglePause()
    fun skipRest() = active.skipRest()
    fun addRest(seconds: Int) = active.addRest(seconds)
    fun skipExercise() = active.skipExercise()
    fun previousExercise() = active.previousExercise()
    fun undoLastSet() = active.undoLastSet()
    fun swap(exerciseId: String) = viewModelScope.launch { active.swap(exerciseId) }
    fun finish() = active.finish()
    fun discard() = active.discard()
    fun retrySave() = active.retrySave()

    private companion object {
        const val KEY = "startedAt"
        const val PLAN = "plan"
        const val SEEN = "learned"
        const val HELD = "held"
    }
}

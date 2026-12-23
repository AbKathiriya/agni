package com.akash.agni.ui.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.domain.prefillFor
import com.akash.agni.data.AgniDatabase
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
    /** Why this weight is suggested. */
    val hint: String? = null,
    val heartRate: Int? = null,
    val done: Boolean = false,
    val summary: Summary? = null,
    val saveFailed: Boolean = false,
    /** Set when a different workout is in the way. */
    val otherWorkout: String? = null,
    /** There is nothing to show: leave the screen. */
    val gone: Boolean = false,
)

/** A thin view of [ActiveWorkout], which owns the workout; clearing this changes nothing. */
class PlayerViewModel(
    private val active: ActiveWorkout,
    private val db: AgniDatabase,
    private val saved: SavedStateHandle,
    weightUnit: Flow<WeightUnit>,
    private val heartRate: suspend () -> Int?,
    workoutId: String,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val workout = Plan.byId[workoutId] ?: Plan.lowerCore

    val unit = weightUnit.stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.LB)

    private val _state = MutableStateFlow(PlayerState())
    val state = _state.asStateFlow()

    /** Start time of the workout this screen shows; kept so that a restored screen does not start a new one. */
    private var startedAt: Long? = saved[KEY]

    init {
        val restored = startedAt
        viewModelScope.launch {
            combine(active.session, active.finished) { s, f -> s to f }.collect { refresh() }
        }
        viewModelScope.launch {
            if (restored == null) {
                open()
            } else if (active.session.value?.startedAt != restored && active.finished.value?.startedAt != restored) {
                _state.update { it.copy(gone = true) }
            }
        }
        viewModelScope.launch {
            combine(state, unit) { s, u -> s.session?.shownBlock to u }.distinctUntilChanged().collect { (block, u) ->
                val hint = block?.takeIf { it.kind == Kind.REPS }?.let { prefillFor(db, u, it).hint }
                _state.update { it.copy(hint = hint) }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val bpm = heartRate()
                _state.update { it.copy(heartRate = bpm) }
                delay(30_000)
            }
        }
    }

    private suspend fun open() {
        when (val opened = active.open(workout)) {
            is ActiveWorkout.Opened.Running -> {
                startedAt = opened.startedAt
                saved[KEY] = opened.startedAt
                _state.update { it.copy(otherWorkout = null) }
                refresh()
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

    private fun refresh() {
        val id = startedAt ?: return
        val s = active.session.value?.takeIf { it.startedAt == id }
        val finished = active.finished.value?.takeIf { it.startedAt == id }
        val t = now()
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
                gone = finished?.nothing == true || (!done && s == null),
            )
        }
    }

    /** Called about four times a second, only while the screen is visible. */
    fun tick() {
        active.tick()
        refresh()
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
    }
}

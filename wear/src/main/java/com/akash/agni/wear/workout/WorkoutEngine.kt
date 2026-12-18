package com.akash.agni.wear.workout

import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.sync.ExerciseHint
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WatchSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class Phase { WORK, REST, DONE }

data class PlayerState(
    val blockIndex: Int = 0,
    val set: Int = 1,
    val phase: Phase = Phase.WORK,
    /** Countdown for timed work, cardio and rest. */
    val secondsLeft: Int = 0,
    val phaseTotal: Int = 0,
    val running: Boolean = true,
    val reps: Int = 10,
    val weightKg: Double = 0.0,
    val switchSides: Boolean = false,
    val heartRate: Int? = null,
    val elapsedSec: Int = 0,
    val setsDone: Int = 0,
    val nextBlockIndex: Int = 0,
    val nextSet: Int = 1,
    val summary: Summary? = null,
)

data class Summary(
    val minutes: Int,
    val sets: Int,
    val avgHr: Int?,
    val maxHr: Int?,
    val kcal: Int?,
    val completed: Boolean,
    val discarded: Boolean,
    /** Queued on the Data Layer; it reaches the phone as soon as they're connected. */
    val queued: Boolean,
)

/**
 * The watch version of the phone's workout player: same flow (work, rest, next set), same rules for when a
 * workout counts as completed (half the sets or more), but it measures heart rate on the wrist and hands the
 * finished session to [onEnd] to send to the phone. [onEnd] gets null when the workout is discarded.
 */
class WorkoutEngine(
    val workout: Workout,
    val planValue: String,
    private val hints: Map<String, ExerciseHint>,
    val unit: WeightUnit,
    private val scope: CoroutineScope,
    private val buzz: (Long) -> Unit,
    private val onEnd: suspend (WatchSession?) -> Boolean,
) {
    private val blocks = workout.blocks
    private val startedAt = System.currentTimeMillis()
    private val sets = mutableListOf<WatchSet>()
    private val totalSets = blocks.sumOf { it.sets }

    private var hrSum = 0L
    private var hrCount = 0
    private var hrMax = 0
    private var kcalTotal: Double? = null

    private val _state = MutableStateFlow(PlayerState())
    val state = _state.asStateFlow()

    val block: Block get() = blocks[_state.value.blockIndex]
    fun blockAt(index: Int): Block? = blocks.getOrNull(index)
    val blockCount get() = blocks.size

    fun hintFor(b: Block): String? = hints[b.exerciseId]?.hint

    init {
        enterWork(0, 1)
        scope.launch { tick() }
    }

    @Synchronized
    fun onHeartRate(bpm: Int) {
        if (bpm !in 30..230) return
        hrSum += bpm
        hrCount++
        if (bpm > hrMax) hrMax = bpm
        _state.update { it.copy(heartRate = bpm) }
    }

    fun onCalories(total: Double) {
        kcalTotal = total
    }

    private suspend fun tick() {
        while (true) {
            delay(1000)
            val s = _state.value
            if (s.phase == Phase.DONE) return
            if (!s.running) continue
            _state.update { it.copy(elapsedSec = it.elapsedSec + 1) }
            val countdown = s.phase == Phase.REST || block.kind != Kind.REPS
            if (!countdown) continue
            val left = s.secondsLeft - 1
            if (s.phase == Phase.WORK && block.kind == Kind.TIMED && block.perSide && left == block.seconds) {
                buzz(150)
                _state.update { it.copy(secondsLeft = left, switchSides = true) }
                continue
            }
            if (left in 1..3) buzz(40)
            if (left <= 0) {
                buzz(400)
                if (s.phase == Phase.REST) startPending() else completeSet()
            } else {
                _state.update { it.copy(secondsLeft = left) }
            }
        }
    }

    private fun enterWork(blockIndex: Int, set: Int) {
        val b = blocks[blockIndex]
        val seconds = when (b.kind) {
            Kind.REPS -> 0
            Kind.TIMED -> if (b.perSide) b.seconds * 2 else b.seconds
            Kind.CARDIO -> b.seconds
        }
        val sameBlock = blockIndex == _state.value.blockIndex && _state.value.phase != Phase.DONE
        _state.update {
            it.copy(
                blockIndex = blockIndex, set = set, phase = Phase.WORK,
                secondsLeft = seconds, phaseTotal = seconds, switchSides = false,
                reps = if (sameBlock && set > 1) it.reps else (if (b.repsMax > 0) b.repsMax else b.repsMin),
                weightKg = if (set == 1) (if (b.kind == Kind.REPS) hints[b.exerciseId]?.weightKg ?: 0.0 else 0.0) else it.weightKg,
            )
        }
    }

    fun setReps(delta: Int) = _state.update { it.copy(reps = (it.reps + delta).coerceIn(0, 100)) }

    /** One plate step up or down (2.5 kg or 5 lb), snapped so lb values stay whole. */
    fun stepWeight(direction: Int) = _state.update {
        val shown = Math.round(unit.fromKg(it.weightKg) / unit.step * 2) / 2.0 * unit.step
        it.copy(weightKg = unit.toKg((shown + direction * unit.step).coerceIn(0.0, 900.0)))
    }

    fun toggleRunning() = _state.update { it.copy(running = !it.running) }

    /** "Done set" for rep sets; also ends a timed or cardio block early. */
    fun completeSet() {
        val s = _state.value
        if (s.phase != Phase.WORK) return
        val b = block
        sets += WatchSet(
            exerciseId = b.exerciseId, setIndex = s.set,
            reps = if (b.kind == Kind.REPS) s.reps else 0,
            weightKg = if (b.kind == Kind.REPS) s.weightKg else 0.0,
            seconds = if (b.kind == Kind.REPS) 0 else s.phaseTotal - s.secondsLeft,
        )
        _state.update { it.copy(setsDone = it.setsDone + 1) }
        val lastSetOfBlock = s.set >= b.sets
        val lastBlock = s.blockIndex >= blocks.lastIndex
        when {
            lastSetOfBlock && lastBlock -> finish()
            b.restSec <= 0 -> if (lastSetOfBlock) enterWork(s.blockIndex + 1, 1) else enterWork(s.blockIndex, s.set + 1)
            else -> {
                val (nb, ns) = if (lastSetOfBlock) s.blockIndex + 1 to 1 else s.blockIndex to s.set + 1
                _state.update {
                    it.copy(
                        phase = Phase.REST, secondsLeft = b.restSec, phaseTotal = b.restSec, running = true,
                        nextBlockIndex = nb, nextSet = ns,
                    )
                }
            }
        }
    }

    private fun startPending() = enterWork(_state.value.nextBlockIndex, _state.value.nextSet)

    fun skipRest() {
        if (_state.value.phase == Phase.REST) startPending()
    }

    fun addRest(seconds: Int) = _state.update {
        if (it.phase == Phase.REST) it.copy(secondsLeft = it.secondsLeft + seconds, phaseTotal = it.phaseTotal + seconds) else it
    }

    fun skipExercise() {
        val s = _state.value
        if (s.blockIndex >= blocks.lastIndex) finish() else enterWork(s.blockIndex + 1, 1)
    }

    fun previousExercise() {
        val s = _state.value
        enterWork((s.blockIndex - 1).coerceAtLeast(0), 1)
    }

    /** Throw the session away: nothing is sent to the phone. */
    fun discard() {
        if (_state.value.phase == Phase.DONE) return
        _state.update { it.copy(phase = Phase.DONE, running = false) }
        scope.launch {
            onEnd(null)
            val minutes = ((System.currentTimeMillis() - startedAt) / 60_000).toInt()
            _state.update { it.copy(summary = Summary(minutes, sets.size, null, null, null, completed = false, discarded = true, queued = false)) }
        }
    }

    fun finish() {
        if (_state.value.phase == Phase.DONE) return
        _state.update { it.copy(phase = Phase.DONE, running = false) }
        scope.launch {
            val end = System.currentTimeMillis()
            val avg = synchronized(this@WorkoutEngine) { if (hrCount > 0) (hrSum.toDouble() / hrCount).roundToInt() else null }
            val max = hrMax.takeIf { it > 0 }
            val session = WatchSession(
                planValue = planValue, startedAt = startedAt, endedAt = end,
                avgHr = avg, maxHr = max, kcalTotal = kcalTotal, sets = sets.toList(),
            )
            val queued = onEnd(session)
            val minutes = ((end - startedAt) / 60_000).toInt()
            _state.update {
                it.copy(
                    summary = Summary(
                        minutes, sets.size, avg, max, kcalTotal?.roundToInt(),
                        completed = sets.size * 2 >= totalSets, discarded = false, queued = queued,
                    )
                )
            }
        }
    }
}

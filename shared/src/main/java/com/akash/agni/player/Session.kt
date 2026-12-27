package com.akash.agni.player

import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import kotlin.math.floor

enum class Phase { WORK, REST, DONE }

/** What to buzz or say. Only [SessionEngine.advance] gives cues. */
enum class Cue { COUNTDOWN, SWITCH_SIDES, WORK_END, REST_END, HARD, EASY, HALF_REST }

/** One logged set. [setIndex] 0 is the light warm-up set, which never counts for progress. */
data class DoneSet(
    val exerciseId: String,
    val setIndex: Int,
    val reps: Int,
    val weightKg: Double,
    val seconds: Int,
    /** Reps left in the tank, 0..4; null when not asked or not answered. */
    val rir: Int?,
    val at: Long,
    /** Position in [Session.blocks]; a set is logged once per block and index. */
    val blockIndex: Int = 0,
)

/**
 * What a block starts with. [reps] 0 means the top of the block's rep range. [warmupWeightKg] is used for
 * set 0 only (see [warmupWeightKg] to work it out). Cardio and timed blocks can use the defaults.
 */
data class SetStart(val reps: Int = 0, val weightKg: Double = 0.0, val warmupWeightKg: Double = 0.0)

/**
 * A running (or just ended) workout: immutable, and all that is needed to continue after a restart.
 * Times are epoch milliseconds. Change it only through [SessionEngine].
 */
data class Session(
    val planValue: String,
    val title: String,
    /** The blocks for this session (the coach may have changed them). Never look them up in Plan again. */
    val blocks: List<Block>,
    val cardioOnly: Boolean,
    /** One per block, fixed at the start so that a resume does not need the database. */
    val starts: List<SetStart>,
    val startedAt: Long,
    val blockIndex: Int,
    val set: Int,
    val phase: Phase,
    /** When the running timer ends. Null while paused, when done, and in a rep set (which has no timer). */
    val phaseEndsAt: Long?,
    /** Time left on the timer while paused. */
    val pausedLeftMs: Long?,
    val phaseTotalSec: Int,
    /** When the current pause began; null when not paused. */
    val pausedAt: Long?,
    /** All finished pauses. */
    val pausedTotalMs: Long,
    val endedAt: Long?,
    /** Of the current set in WORK, of the coming set in REST. */
    val reps: Int,
    val weightKg: Double,
    /** In REST: the set that comes next. */
    val nextBlockIndex: Int,
    val nextSet: Int,
    val sets: List<DoneSet>,
    /** How far into the current timer (ms) cues have been given; -1 for none. */
    val cueMark: Long,
    /** Counts what you did, on either device, so that the newer state wins (see sync/LiveSync). */
    val rev: Int = 0,
    /** Counts the timers that ended by themselves since [rev] changed. */
    val auto: Int = 0,
) {
    val isPaused: Boolean get() = pausedAt != null
    val block: Block get() = blocks[blockIndex]
    /** The block to show: in REST the one that comes next, else the current one. */
    val shownBlockIndex: Int get() = if (phase == Phase.REST) nextBlockIndex else blockIndex
    val shownBlock: Block get() = blocks[shownBlockIndex]
    /** Real sets done (the warm-up set is not counted). */
    val setsDone: Int get() = sets.count { it.setIndex > 0 }
}

data class Step(val session: Session, val cues: List<Cue>)

/** Seconds that a block's timer runs for one set; 0 for rep sets. A per-side hold runs both sides in one go. */
val Block.timerSec: Int
    get() = when (kind) {
        Kind.REPS -> 0
        Kind.TIMED -> if (perSide) seconds * 2 else seconds
        Kind.CARDIO -> seconds
    }.coerceAtLeast(0)

/** One dumbbell or plate step up (+1) or down (-1) in this unit, snapped so that lb values stay whole. */
fun WeightUnit.stepped(kg: Double, direction: Int): Double {
    val shown = Math.round(fromKg(kg) / step * 2) / 2.0 * step
    return toKg((shown + direction * step).coerceIn(0.0, 900.0))
}

/** Half of the start weight, rounded down to a weight that exists in this unit. */
fun WeightUnit.warmupWeightKg(startKg: Double): Double =
    toKg(floor(fromKg(startKg) / 2 / step + 1e-6).coerceAtLeast(0.0) * step)

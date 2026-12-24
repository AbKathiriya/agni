package com.akash.agni.player

import com.akash.agni.data.Block
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Workout

/**
 * The one workout player for the phone and the watch: pure functions from (Session, now) to Session.
 * `now` is always `System.currentTimeMillis()`. Timers store their end time, so nothing counts ticks.
 *
 * ## Phone ViewModel
 * ```
 * val store = SessionStore(File(context.filesDir, "session.json"))
 * // Read every prefill first (the lambda cannot suspend).
 * val starts = workout.blocks.associateWith { b ->
 *     val p = prefillFor(db, unit, b)
 *     SetStart(weightKg = p.weightKg, warmupWeightKg = unit.warmupWeightKg(p.weightKg))
 * }
 * var session = store.load()                                     // "Resume workout"
 *     ?: SessionEngine.start(workout, planValue, now()) { starts.getValue(it) }
 *
 * fun apply(new: Session) {                                      // every button and every advance
 *     if (new != session) { session = new; store.save(new); state.value = new }
 * }
 * // while the screen is visible:
 * while (isActive) {
 *     val step = SessionEngine.advance(session, now())
 *     apply(step.session)
 *     step.cues.forEach(::buzz)   // COUNTDOWN 40 ms, SWITCH_SIDES / HARD / EASY 150 ms, WORK_END / REST_END 400 ms
 *     secondsLeft.value = SessionEngine.secondsLeft(session, now())
 *     delay(250)
 * }
 * ```
 * When `session.phase == Phase.DONE`, save `session.sets` (with `session.blocks`, `startedAt`, `endedAt`,
 * [isCompleted]) outside the screen's scope, then `store.clear()`. To discard, just `store.clear()`.
 *
 * ## Watch service
 * The service owns the same Session and SessionStore and runs the same loop. When it cannot loop (asleep),
 * set an exact alarm for [nextCueAt] and call [advance] when it fires; then set the next alarm from the new
 * session. Redraws use [secondsLeft] and [elapsedSec], never a counter.
 *
 * ## Late calls
 * [advance] may come seconds or an hour late. The timer that was running ends at its own end time: a timed
 * or cardio set is logged in full, and its rest starts from that moment, not from the call. A rep set is
 * never completed by time. A timed or cardio set that was only due to begin more than [LATE_START_MS]
 * ago is not started behind your back: it waits, paused with its full time, for [togglePause]. So one
 * long sleep logs at most the set that was running, never the planks or blocks after it. (Sets that follow
 * with no rest and are called within that limit chain as usual.) Cues older than 2 s are dropped, except
 * the last WORK_END or REST_END.
 *
 * ## Going back
 * A set is logged once per block and index. [previousExercise] enters the earlier block at its first set
 * that is not logged, or at its last set if all are; doing it again replaces the log (for timed and cardio
 * sets the longer time is kept). Moving forward skips blocks that are fully logged.
 */
object SessionEngine {
    const val LATE_START_MS = 15_000L
    private const val STALE_CUE_MS = 2_000L
    private const val WARMUP_REST_SEC = 30
    private const val MIN_CARDIO_SEC = 30
    private const val MIN_TIMED_SEC = 5
    /** After this long without activity, [finish] ends the workout at the last activity, not at "now". */
    private const val IDLE_END_MS = 30 * 60_000L

    fun start(workout: Workout, planValue: String, now: Long, start: (Block) -> SetStart): Session {
        val blocks = workout.blocks
        val empty = Session(
            planValue = planValue, title = workout.title, blocks = blocks, cardioOnly = workout.cardioOnly,
            starts = blocks.map { clean(start(it)) }, startedAt = now, blockIndex = 0, set = 1, phase = Phase.DONE,
            phaseEndsAt = null, pausedLeftMs = null, phaseTotalSec = 0, pausedAt = null, pausedTotalMs = 0,
            endedAt = now, reps = 0, weightKg = 0.0, nextBlockIndex = 0, nextSet = 1, sets = emptyList(), cueMark = -1,
        )
        val first = entryFrom(empty, 0) ?: return empty
        return enterWork(empty.copy(endedAt = null), first.first, first.second, now)
    }

    /** Moves the timers on to [now] and returns the cues that are due. The same session if nothing happened. */
    fun advance(s: Session, now: Long): Step {
        var cur = s
        val cues = mutableListOf<Pair<Cue, Long>>() // cue to age in ms
        while (cur.phase != Phase.DONE) {
            var end = cur.phaseEndsAt ?: break
            val totalMs = cur.phaseTotalSec * 1000L
            // The clock went backwards: never wait longer than one full timer.
            if (end - now > totalMs) {
                end = now + totalMs
                cur = cur.copy(phaseEndsAt = end)
            }
            val position = totalMs - (end - now).coerceAtLeast(0)
            val due = cueTimes(cur).filter { it.first > cur.cueMark && it.first <= position }
            if (due.isNotEmpty()) {
                due.forEach { (at, cue) -> cues += cue to (now - (end - totalMs + at)) }
                cur = cur.copy(cueMark = due.last().first)
            }
            if (now < end) break
            cues += (if (cur.phase == Phase.REST) Cue.REST_END else Cue.WORK_END) to (now - end)
            val late = now - end > LATE_START_MS
            cur = if (cur.phase == Phase.REST) {
                enterWork(cur, cur.nextBlockIndex, cur.nextSet, end, keepValues = true, waitIfTimed = late)
            } else {
                leaveSet(log(cur, cur.phaseTotalSec, null, end), end, waitIfTimed = late)
            }
        }
        val lastEnd = cues.indexOfLast { it.first == Cue.WORK_END || it.first == Cue.REST_END }
        return Step(cur, cues.filterIndexed { i, c -> c.second <= STALE_CUE_MS || i == lastEnd }.map { it.first })
    }

    /** "Done set". Also ends a timed or cardio set early, logging the time done if it is long enough. */
    fun completeSet(s: Session, now: Long, rir: Int? = null): Session {
        if (s.phase != Phase.WORK) return s
        val end = s.phaseEndsAt
        val at = if (end != null && now > end) end else now
        val resumed = unpause(s, at)
        val logged = if (s.block.kind == Kind.REPS) log(resumed, 0, rir, at) else logPartial(resumed, at, rir)
        return leaveSet(logged, at)
    }

    /** Answers "how many more could you do?" for the set logged last. */
    fun rateLast(s: Session, rir: Int?): Session {
        val last = s.sets.lastOrNull() ?: return s
        return s.copy(sets = s.sets.dropLast(1) + last.copy(rir = rir?.coerceIn(0, 4)))
    }

    fun setReps(s: Session, reps: Int): Session = if (s.phase == Phase.DONE) s else s.copy(reps = reps.coerceIn(0, 100))

    fun setWeight(s: Session, weightKg: Double): Session =
        if (s.phase == Phase.DONE || weightKg.isNaN()) s else s.copy(weightKg = weightKg.coerceIn(0.0, 900.0))

    fun togglePause(s: Session, now: Long): Session = when {
        s.phase == Phase.DONE -> s
        s.isPaused -> unpause(s, now)
        else -> s.copy(pausedAt = now, pausedLeftMs = s.phaseEndsAt?.let { leftMs(s, now) }, phaseEndsAt = null)
    }

    fun skipRest(s: Session, now: Long): Session =
        if (s.phase != Phase.REST) s else enterWork(unpause(s, now), s.nextBlockIndex, s.nextSet, now, keepValues = true)

    /** Longer rest (or shorter, with a negative [sec]). */
    fun addRest(s: Session, sec: Int, now: Long): Session {
        if (s.phase != Phase.REST) return s
        val add = sec.coerceIn(-3600, 3600)
        val left = (leftMs(s, now) + add * 1000L).coerceAtLeast(0)
        val total = (s.phaseTotalSec + add).coerceAtLeast(ceilSec(left))
        return if (s.isPaused) s.copy(pausedLeftMs = left, phaseTotalSec = total)
        else s.copy(phaseEndsAt = now + left, phaseTotalSec = total)
    }

    fun skipExercise(s: Session, now: Long): Session {
        if (s.phase == Phase.DONE) return s
        val cur = logPartial(unpause(s, now), now)
        val next = entryFrom(cur, cur.blockIndex + 1) ?: return end(cur, now)
        return enterWork(cur, next.first, next.second, now)
    }

    fun previousExercise(s: Session, now: Long): Session {
        if (s.phase == Phase.DONE) return s
        val cur = logPartial(unpause(s, now), now)
        val index = (cur.blockIndex - 1).coerceAtLeast(0)
        val set = firstOpenSet(cur, index) ?: cur.blocks[index].sets.coerceAtLeast(1)
        return enterWork(cur, index, set, now)
    }

    /**
     * Uses another exercise from the shown block's swaps (the old one stays in the list, so you can go back).
     * Sets and reps stay; sets already logged keep their id; a running timer keeps running.
     */
    fun swapExercise(s: Session, exerciseId: String, start: (Block) -> SetStart, now: Long): Session {
        if (s.phase == Phase.DONE) return s
        val index = s.shownBlockIndex
        val old = s.blocks[index]
        if (exerciseId !in old.swaps || exerciseId !in Exercises.byId) return s
        val block = old.copy(exerciseId = exerciseId, swaps = listOf(old.exerciseId) + (old.swaps - exerciseId))
        val swapped = s.copy(
            blocks = s.blocks.replaced(index, block),
            starts = s.starts.replaced(index, clean(start(block))),
        )
        val values = valuesFor(swapped, index, if (s.phase == Phase.REST) s.nextSet else s.set)
        return swapped.copy(reps = values.first, weightKg = values.second)
    }

    /** Removes the set logged last and goes back to it, with what you had entered. */
    fun undoLastSet(s: Session, now: Long): Session {
        val last = s.sets.lastOrNull() ?: return s
        var cur = unpause(s, now).copy(sets = s.sets.dropLast(1), endedAt = null)
        val block = cur.blocks[last.blockIndex]
        if (block.exerciseId != last.exerciseId) {
            val swaps = listOf(block.exerciseId) + (block.swaps - last.exerciseId)
            cur = cur.copy(blocks = cur.blocks.replaced(last.blockIndex, block.copy(exerciseId = last.exerciseId, swaps = swaps)))
        }
        cur = enterWork(cur, last.blockIndex, last.setIndex, now)
        if (block.kind == Kind.REPS) return cur.copy(reps = last.reps, weightKg = last.weightKg)
        // A timer ended by mistake continues with what was left of it.
        val left = cur.phaseTotalSec - last.seconds
        return if (left <= 0) cur else cur.copy(phaseEndsAt = now + left * 1000L, cueMark = last.seconds * 1000L)
    }

    fun finish(s: Session, now: Long): Session {
        if (s.phase == Phase.DONE) return s
        val running = s.phaseEndsAt?.let { minOf(now, it) }
        val lastActive = listOfNotNull(s.startedAt, s.sets.maxOfOrNull { it.at }, running, s.pausedAt).maxOf { it }
        val at = if (now - lastActive > IDLE_END_MS) lastActive else now.coerceAtLeast(s.startedAt)
        return end(logPartial(unpause(s, at), at), at)
    }

    /** Seconds on the timer, rounded up; 0 in a rep set and when done. */
    fun secondsLeft(s: Session, now: Long): Int = if (s.phase == Phase.DONE) 0 else ceilSec(leftMs(s, now))

    /** Workout time without pauses. */
    fun elapsedSec(s: Session, now: Long): Int {
        val until = s.endedAt ?: s.pausedAt ?: now
        return ((until - s.startedAt - s.pausedTotalMs) / 1000).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }

    /** Cardio-only: at least half of the planned time was done. Otherwise: at least half of the real sets. */
    fun isCompleted(s: Session): Boolean =
        if (s.cardioOnly) {
            val planned = s.blocks.sumOf { it.sets * it.timerSec }
            val done = s.sets.sumOf { it.seconds }
            done > 0 && done * 2 >= planned
        } else {
            s.setsDone > 0 && s.setsDone * 2 >= s.blocks.sumOf { it.sets }
        }

    /** True in the hard part of an interval block. */
    fun isHard(s: Session, now: Long): Boolean {
        val intervals = s.block.intervals ?: return false
        if (s.phase != Phase.WORK || intervals.roundSec <= 0) return false
        return intervals.isHard(positionSec(s, now), s.phaseTotalSec)
    }

    /** Seconds until the next hard/easy change (or the end); 0 outside an interval block. */
    fun partSecondsLeft(s: Session, now: Long): Int {
        val intervals = s.block.intervals ?: return 0
        if (s.phase != Phase.WORK || intervals.roundSec <= 0) return 0
        val position = positionSec(s, now)
        val next = cueTimes(s).firstOrNull { (at, cue) -> (cue == Cue.HARD || cue == Cue.EASY) && at > position * 1000L }
        return (next?.let { (it.first / 1000).toInt() } ?: s.phaseTotalSec) - position
    }

    /** When [advance] next has something to say (countdown ticks apart), for an alarm. Null if no timer runs. */
    fun nextCueAt(s: Session, now: Long): Long? {
        val end = s.phaseEndsAt ?: return null
        val start = end - s.phaseTotalSec * 1000L
        val next = cueTimes(s).firstOrNull { it.second != Cue.COUNTDOWN && it.first > s.cueMark && start + it.first > now }
        return next?.let { start + it.first } ?: end
    }

    // ---------- inside ----------

    /** Cues of the current timer except its end, as (ms from its start) in order. */
    private fun cueTimes(s: Session): List<Pair<Long, Cue>> {
        val total = s.phaseTotalSec * 1000L
        val out = mutableListOf<Pair<Long, Cue>>()
        if (s.phase == Phase.REST) {
            // Half of the planned rest, so that adding time does not give it twice.
            val rest = if (s.set == 0) WARMUP_REST_SEC else s.block.restSec
            if (rest >= WARMUP_REST_SEC) out += rest * 500L to Cue.HALF_REST
        } else if (s.phase == Phase.WORK) {
            val b = s.block
            if (b.kind == Kind.TIMED && b.perSide) out += b.seconds * 1000L to Cue.SWITCH_SIDES
            val intervals = b.intervals
            if (intervals != null && intervals.roundSec > 0) {
                repeat(intervals.rounds(s.phaseTotalSec)) { round ->
                    val at = round * intervals.roundSec * 1000L
                    out += at to Cue.HARD
                    out += at + intervals.hardSec * 1000L to Cue.EASY
                }
            }
        }
        for (left in 3 downTo 1) if (total > left * 1000L) out += total - left * 1000L to Cue.COUNTDOWN
        return out.filter { it.first < total }.sortedBy { it.first }
    }

    private fun positionSec(s: Session, now: Long) = ((s.phaseTotalSec * 1000L - leftMs(s, now)) / 1000).toInt()

    private fun leftMs(s: Session, now: Long): Long {
        val total = s.phaseTotalSec * 1000L
        val left = s.pausedLeftMs ?: s.phaseEndsAt?.let { it - now } ?: 0L
        return left.coerceIn(0L, total.coerceAtLeast(0L))
    }

    private fun ceilSec(ms: Long) = ((ms + 999) / 1000).toInt()

    private fun unpause(s: Session, now: Long): Session {
        val since = s.pausedAt ?: return s
        return s.copy(
            pausedAt = null,
            pausedTotalMs = s.pausedTotalMs + (now - since).coerceAtLeast(0),
            phaseEndsAt = s.pausedLeftMs?.let { now + it },
            pausedLeftMs = null,
        )
    }

    private fun clean(x: SetStart) = SetStart(
        reps = x.reps.coerceIn(0, 100),
        weightKg = if (x.weightKg.isNaN()) 0.0 else x.weightKg.coerceIn(0.0, 900.0),
        warmupWeightKg = if (x.warmupWeightKg.isNaN()) 0.0 else x.warmupWeightKg.coerceIn(0.0, 900.0),
    )

    private fun hasWarmup(b: Block) = b.warmupSet && b.kind == Kind.REPS

    /** The first set of a block that is not logged yet; null if all are. */
    private fun firstOpenSet(s: Session, index: Int): Int? {
        val logged = s.sets.filter { it.blockIndex == index }.map { it.setIndex }.toSet()
        if (logged.isEmpty() && hasWarmup(s.blocks[index]) && s.blocks[index].sets > 0) return 0
        return (1..s.blocks[index].sets).firstOrNull { it !in logged }
    }

    private fun entryFrom(s: Session, from: Int): Pair<Int, Int>? {
        for (i in from until s.blocks.size) return i to (firstOpenSet(s, i) ?: continue)
        return null
    }

    /** What you did in the set before (same block and exercise), else the block's start values. */
    private fun valuesFor(s: Session, index: Int, set: Int): Pair<Int, Double> {
        val b = s.blocks[index]
        val start = s.starts[index]
        val before = s.sets
            .filter { it.blockIndex == index && it.exerciseId == b.exerciseId && it.setIndex in 1..set }
            .maxByOrNull { it.setIndex }
        if (before != null && b.kind == Kind.REPS) return before.reps to before.weightKg
        val reps = if (start.reps > 0) start.reps else if (b.repsMax > 0) b.repsMax else b.repsMin
        val weight = if (b.kind != Kind.REPS) 0.0 else if (set == 0) start.warmupWeightKg else start.weightKg
        return reps to weight
    }

    /** [keepValues] after a rest, where reps and weight are already those of this set (maybe edited). */
    private fun enterWork(
        s: Session,
        index: Int,
        set: Int,
        at: Long,
        keepValues: Boolean = false,
        waitIfTimed: Boolean = false,
    ): Session {
        val seconds = s.blocks[index].timerSec
        val values = if (keepValues) s.reps to s.weightKg else valuesFor(s, index, set)
        val wait = waitIfTimed && seconds > 0
        return s.copy(
            blockIndex = index, set = set, phase = Phase.WORK, nextBlockIndex = index, nextSet = set,
            phaseTotalSec = seconds,
            phaseEndsAt = if (seconds > 0 && !wait) at + seconds * 1000L else null,
            pausedLeftMs = if (wait) seconds * 1000L else null,
            pausedAt = if (wait) at else null,
            reps = values.first, weightKg = values.second, cueMark = -1,
        )
    }

    /** Rest, the next set or the end, after the current set. */
    private fun leaveSet(s: Session, at: Long, waitIfTimed: Boolean = false): Session {
        val b = s.block
        val next = if (s.set < b.sets) s.blockIndex to s.set + 1
        else entryFrom(s, s.blockIndex + 1) ?: return end(s, at)
        val rest = if (s.set == 0) WARMUP_REST_SEC else b.restSec
        if (rest <= 0) return enterWork(s, next.first, next.second, at, waitIfTimed = waitIfTimed)
        val values = valuesFor(s, next.first, next.second)
        return s.copy(
            phase = Phase.REST, nextBlockIndex = next.first, nextSet = next.second,
            phaseTotalSec = rest, phaseEndsAt = at + rest * 1000L, pausedLeftMs = null, pausedAt = null,
            reps = values.first, weightKg = values.second, cueMark = -1,
        )
    }

    private fun log(s: Session, seconds: Int, rir: Int?, at: Long): Session {
        val b = s.block
        val reps = b.kind == Kind.REPS
        val done = DoneSet(
            exerciseId = b.exerciseId, setIndex = s.set, reps = if (reps) s.reps else 0,
            weightKg = if (reps) s.weightKg else 0.0, seconds = seconds, rir = rir?.coerceIn(0, 4), at = at,
            blockIndex = s.blockIndex,
        )
        val old = s.sets.firstOrNull { it.blockIndex == done.blockIndex && it.setIndex == done.setIndex }
        if (old != null && old.seconds > done.seconds) return s
        return s.copy(sets = s.sets.filter { it !== old } + done)
    }

    /** Logs the time done in a timed or cardio set that is left early, if it is long enough to count. */
    private fun logPartial(s: Session, at: Long, rir: Int? = null): Session {
        if (s.phase != Phase.WORK || s.block.kind == Kind.REPS) return s
        val done = ((s.phaseTotalSec * 1000L - leftMs(s, at)) / 1000).toInt()
        val min = if (s.block.kind == Kind.CARDIO) MIN_CARDIO_SEC else MIN_TIMED_SEC
        return if (done < min) s else log(s, done, rir, at)
    }

    private fun end(s: Session, at: Long): Session = s.copy(
        phase = Phase.DONE, endedAt = at.coerceAtLeast(s.startedAt), phaseEndsAt = null, pausedLeftMs = null,
        pausedAt = null, phaseTotalSec = 0, cueMark = -1,
    )

    private fun <T> List<T>.replaced(index: Int, value: T) = mapIndexed { i, x -> if (i == index) value else x }
}

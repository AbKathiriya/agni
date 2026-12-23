package com.akash.agni.wear.ui

import com.akash.agni.coach.FitWorkout
import com.akash.agni.data.Block
import com.akash.agni.data.DayKind
import com.akash.agni.data.Kind
import com.akash.agni.data.Load
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.data.oneDp
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import kotlin.math.abs

/* What the screens say, without Android, so that it can be tested. */

fun clock(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

fun setLabel(set: Int, block: Block): String = if (set == 0) "Warm-up set" else "Set $set of ${block.sets}"

/** "10–15 reps each side", or "Light and easy" for the warm-up set. */
fun targetLabel(set: Int, block: Block): String {
    if (set == 0) return "Light and easy"
    val reps = if (block.repsMax > block.repsMin) "${block.repsMin}–${block.repsMax}" else "${block.repsMin}"
    return "$reps reps" + if (block.perSide) " each side" else ""
}

/** True when a weight belongs on the screen: always for weights and machines, else only when one was entered. */
fun usesWeight(block: Block, weightKg: Double): Boolean =
    block.exercise.load in listOf(Load.DUMBBELL, Load.MACHINE, Load.CABLE) || weightKg > 0

fun weightLabel(kg: Double, unit: WeightUnit): String = "${unit.fromKg(kg).oneDp()} ${unit.label}"

fun dayKindOf(planValue: String): DayKind = Plan.fromValue(planValue)?.dayKind ?: DayKind.WALK

/** What the home screen shows about today. */
data class Today(val kind: DayKind, val name: String, val minutes: Int, val workout: Workout)

/**
 * [planned] is today's workout of the plan and [actual] what will really run (the coach may have changed its
 * blocks). Then the time is worked out from the blocks, not copied from the plan.
 */
fun todayOf(planned: Workout, actual: Workout): Today {
    val minutes = if (actual.blocks == planned.blocks) planned.minutes else (FitWorkout.seconds(actual) + 59) / 60
    val kind = actual.dayKind
    val name = if (actual.cardioOnly || kind == DayKind.REST) actual.title else kind.label
    return Today(kind, name, minutes, actual)
}

/**
 * The dimmed screen. It is drawn about once a minute, so it has nothing that counts: a running timer is
 * shown as the clock time when it ends.
 */
data class AmbientFace(val label: String, val big: String, val lines: List<String>)

/** [time] formats an epoch time as the watch clock does. */
fun ambientFace(
    s: Session,
    unit: WeightUnit,
    now: Long,
    time: (Long) -> String,
    /** The workout was thrown away; its session stays in the phase it was left in. */
    discarded: Boolean = false,
    /** It was saved (the service has a summary for it). */
    ended: Boolean = false,
): AmbientFace {
    if (discarded) return AmbientFace("Nothing saved", "0", listOf("sets saved"))
    if (ended || s.phase == Phase.DONE) {
        return AmbientFace("Workout done", "${s.sets.size}", listOf(if (s.sets.size == 1) "set" else "sets"))
    }
    val block = s.shownBlock
    val name = block.exercise.name
    val end = s.phaseEndsAt
    if (s.phase == Phase.REST) {
        val next = listOfNotNull(
            "Next: $name",
            if (block.kind == Kind.CARDIO) block.prescription else setLabel(s.nextSet, block),
        )
        return if (end != null) AmbientFace("Rest ends", time(end), next)
        else AmbientFace("Rest paused", clock(SessionEngine.secondsLeft(s, now)), next)
    }
    if (block.kind == Kind.REPS) {
        val minutes = SessionEngine.elapsedSec(s, now) / 60
        val reps = "${s.reps} reps" + if (s.weightKg > 0) " · ${weightLabel(s.weightKg, unit)}" else ""
        return AmbientFace(name, "${s.reps}", listOf(reps, setLabel(s.set, block), "$minutes min in"))
    }
    val detail = block.intervals?.let { "${it.hardSec} s hard, ${it.easySec} s easy" }
        ?: if (block.kind == Kind.TIMED) setLabel(s.set, block) else null
    return if (end != null) {
        AmbientFace(name, time(end), listOfNotNull("Ends then", detail))
    } else {
        AmbientFace(name, clock(SessionEngine.secondsLeft(s, now)), listOfNotNull("Paused", detail))
    }
}

/**
 * Turns bezel or crown movement into whole steps. A click of the bezel is one big event and gives one step;
 * the small events of a smooth crown add up until they make one.
 */
class RotarySteps(private val pixelsPerStep: Float) {
    private var moved = 0f
    private var at = 0L

    /** +1, -1 or 0 for this movement at [time] (ms). Part of a step is forgotten after a pause. */
    fun add(pixels: Float, time: Long): Int {
        if (pixels * moved < 0 || time - at > FORGET_MS) moved = 0f
        at = time
        moved += pixels
        if (abs(moved) < pixelsPerStep) return 0
        val step = if (moved > 0) 1 else -1
        moved = 0f
        return step
    }

    private companion object {
        const val FORGET_MS = 500L
    }
}

/**
 * Keeps a double tap from reaching the next screen: the buttons of one lie where others were on the one
 * before, so a second tap would log a set that was not done.
 */
class TapGuard(private val quietMs: Long = 500L) {
    private var shown: Any? = null
    private var changedAt: Long? = null

    /** Tell it what is on the screen. The first screen needs no quiet time. */
    fun shows(screen: Any, now: Long) {
        if (screen == shown) return
        if (shown != null) changedAt = now
        shown = screen
    }

    fun open(now: Long): Boolean = changedAt.let { it == null || now - it >= quietMs }
}

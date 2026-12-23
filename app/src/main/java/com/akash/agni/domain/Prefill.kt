package com.akash.agni.domain

import com.akash.agni.coach.Ease
import com.akash.agni.coach.NextWeight
import com.akash.agni.coach.Progression
import com.akash.agni.coach.SetDone
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.Load
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.StartWeight
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.data.oneDp
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/**
 * What a rep exercise starts with: the weight, the reason shown above it, and the reps to fill in set by set.
 * Used by the phone player and sent to the watch.
 */
data class Prefill(val weightKg: Double, val hint: String?, val reps: List<Int> = emptyList()) {
    /** [setNumber] starts at 1; 0 means no reps to suggest. */
    fun repsFor(setNumber: Int): Int = reps.getOrNull(setNumber - 1) ?: reps.lastOrNull() ?: 0
}

/** Week 1, 2, ... of the exercise plan on [date]. */
suspend fun planWeek(settings: SettingsStore, date: LocalDate): Int =
    Progression.week(LocalDate.ofEpochDay(settings.planStartDay.first()), date)

/**
 * The rules are [NextWeight]'s; this only reads your last sets. Warm-up sets (set 0) do not count.
 *
 * [week] and [workout] (the unchanged plan workout) move the rep goal in a heavy block and hold the weight in an
 * easier week. [shiftFor] is the plan's exercise when [b] is one of its swaps. [start] is the guide's first-day
 * guess, shown when you have never done the move.
 */
suspend fun prefillFor(
    db: AgniDatabase,
    unit: WeightUnit,
    b: Block,
    week: Int = 1,
    workout: Workout? = null,
    start: StartWeight? = null,
    shiftFor: String = b.exerciseId,
    ease: Ease = Ease.NORMAL,
): Prefill {
    if (b.kind != Kind.REPS) return Prefill(0.0, null)
    // Newest first from the database; NextWeight wants each day in the order done.
    val history = db.workouts().recentSets(b.exerciseId).asReversed()
        .filter { it.setIndex > 0 }
        .groupBy { it.day }
        .map { (day, sets) ->
            NextWeight.Day(
                LocalDate.ofEpochDay(day),
                sets.map { SetDone(it.exerciseId, it.setIndex, it.reps, it.weightKg, it.seconds, it.rir) },
            )
        }
    val next = NextWeight.next(
        history, b, unit,
        repShift = workout?.let { Progression.repShift(week, it, shiftFor) } ?: 0,
        hold = Progression.isEasyWeek(week),
        ease = ease,
    )
    val weighted = b.exercise.load.let { it == Load.DUMBBELL || it == Load.MACHINE || it == Load.CABLE }
    val hint = if (next.step == NextWeight.Step.FIRST && weighted && start != null) startHint(start, unit) else next.reason
    return Prefill(next.weightKg, hint, next.reps)
}

/** "First time. Try 10 to 15 lb in each hand." */
fun startHint(start: StartWeight, unit: WeightUnit): String {
    fun show(lb: Int): String =
        if (unit == WeightUnit.LB) "$lb" else ((WeightUnit.LB.toKg(lb.toDouble()) * 2).roundToInt() / 2.0).oneDp()
    val range = if (start.minLb == start.maxLb) show(start.minLb) else "${show(start.minLb)} to ${show(start.maxLb)}"
    val each = if (start.each) " in each hand" else ""
    return "First time. Try $range ${unit.label}$each. Go heavier if it is easy."
}

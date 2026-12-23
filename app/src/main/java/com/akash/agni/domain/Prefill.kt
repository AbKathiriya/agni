package com.akash.agni.domain

import com.akash.agni.coach.NextWeight
import com.akash.agni.coach.SetDone
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import java.time.LocalDate

/**
 * What a rep exercise starts with: the weight, the reason shown above it, and the reps to fill in set by set.
 * Used by the phone player and sent to the watch.
 */
data class Prefill(val weightKg: Double, val hint: String?, val reps: List<Int> = emptyList()) {
    /** [setNumber] starts at 1; 0 means no reps to suggest. */
    fun repsFor(setNumber: Int): Int = reps.getOrNull(setNumber - 1) ?: reps.lastOrNull() ?: 0
}

/** The rules are [NextWeight]'s; this only reads your last sets. Warm-up sets (set 0) do not count. */
suspend fun prefillFor(db: AgniDatabase, unit: WeightUnit, b: Block): Prefill {
    if (b.kind != Kind.REPS) return Prefill(0.0, null)
    // Newest first from the database; NextWeight wants each day in the order done.
    val history = db.workouts().recentSets(b.exerciseId).asReversed()
        .filter { it.setIndex > 0 }
        .groupBy { it.day }
        .map { (day, sets) ->
            NextWeight.Day(
                LocalDate.ofEpochDay(day),
                sets.map { SetDone(it.exerciseId, it.setIndex, it.reps, it.weightKg, it.seconds) }, // rir: set after merge
            )
        }
    val next = NextWeight.next(history, b, unit)
    return Prefill(next.weightKg, next.reason, next.reps)
}

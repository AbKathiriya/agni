package com.akash.agni.domain

import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp

/** Starting weight for a rep exercise and the hint shown above it. Used by the phone player and sent to the watch. */
data class Prefill(val weightKg: Double, val hint: String?)

/** Pre-fills the last weight used and suggests progression (+1 plate when you hit the top of the range on every set). */
suspend fun prefillFor(db: AgniDatabase, unit: WeightUnit, b: Block): Prefill {
    if (b.kind != Kind.REPS) return Prefill(0.0, null)
    val recent = db.workouts().recentSets(b.exerciseId)
    val lastDay = recent.firstOrNull()?.day
    val lastSession = recent.filter { it.day == lastDay }
    val lastWeight = lastSession.firstOrNull()?.weightKg ?: 0.0
    val target = if (b.repsMax > 0) b.repsMax else b.repsMin
    val hitTop = lastSession.size >= b.sets && lastSession.all { it.reps >= target }
    val next = lastWeight + unit.stepKg
    fun show(kg: Double) = "${unit.fromKg(kg).oneDp()} ${unit.label}"
    val hint = when {
        lastSession.isEmpty() -> "First time: pick a weight you could lift 2–3 more reps with."
        hitTop && lastWeight > 0 -> "You hit $target on every set last time. Try ${show(next)}."
        lastWeight > 0 -> "Last time: ${show(lastWeight)} × ${lastSession.joinToString("/") { it.reps.toString() }}"
        else -> null
    }
    return Prefill(if (hitTop) next else lastWeight, hint)
}

package com.akash.agni.coach

import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp

/**
 * The reps to aim for in the set in front of you, and the coach line that says the same. Last time's reps are
 * only what gets filled in; the aim is one step past them, so that the big number never asks for less or for a
 * jump to the goal at once.
 */
object RepAim {
    /** The same set on the last day you did the exercise. */
    data class Before(val reps: Int, val weightKg: Double, val rir: Int?)

    /**
     * What [NextWeight] concluded. [building] is true while you collect reps towards [goal]; [upKg] is the weight
     * that follows the goal, 0 when there is none.
     */
    data class Coaching(
        val text: String?, val goal: Int, val upKg: Double = 0.0, val building: Boolean = false, val easy: Boolean = false,
    )

    /**
     * One more than [last], two more when you then had 3 or more left, never above [goal] or below [bottom].
     * The first time, and with a heavier weight than [last] had, it is [bottom]. On an [easy] day it is what you
     * did last time, or [bottom] with a lighter weight.
     */
    fun aim(last: Before?, weightKg: Double, bottom: Int, goal: Int, easy: Boolean = false): Int {
        if (last == null || last.reps <= 0 || weightKg > last.weightKg + .01) return bottom
        if (easy) return if (weightKg < last.weightKg - .01) bottom else last.reps.coerceIn(bottom, maxOf(bottom, goal))
        val more = if ((last.rir ?: 0) >= 3) 2 else 1
        return (last.reps + more).coerceIn(bottom, maxOf(bottom, goal))
    }

    /** "You did 11. Try 12. At 15 on every set you go up to 25 lb." */
    fun line(coaching: Coaching, last: Before?, weightKg: Double, aim: Int, unit: WeightUnit): String? {
        if (!coaching.building || last == null || last.reps <= 0) return coaching.text
        if (weightKg > last.weightKg + .01) return "Heavier than last time. Start with $aim."
        val next = if (coaching.upKg > 0) {
            "At ${coaching.goal} on every set you go up to ${unit.fromKg(coaching.upKg).oneDp()} ${unit.label}."
        } else {
            "Build up to ${coaching.goal} on every set."
        }
        return "You did ${last.reps}. Try $aim. $next"
    }
}

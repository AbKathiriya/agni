package com.akash.agni.coach

import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * How the plan grows by week (week 1 starts on the day you start the new plan):
 * weeks 1 and 2 use two sets; the incline walk goes from 30 to 40 minutes; six training weeks make a block and
 * every 7th week is easier; in blocks 2, 4, ... the big moves use rep ranges two reps lower, so weights go up.
 */
object Progression {
    const val EASY_EVERY = 7
    const val HEAVY_REP_SHIFT = -2

    data class Adjusted(val workout: Workout, val changes: List<String>)

    fun week(planStart: LocalDate, date: LocalDate): Int =
        (ChronoUnit.DAYS.between(planStart, date).coerceAtLeast(0) / 7).toInt() + 1

    fun isEasyWeek(week: Int) = week % EASY_EVERY == 0

    private fun isHeavyBlock(week: Int) = !isEasyWeek(week) && ((week - 1) / EASY_EVERY) % 2 == 1

    /** Pass to [NextWeight.next] as `repShift`: how far this week moves the rep goal of this exercise. */
    fun repShift(week: Int, workout: Workout, exerciseId: String): Int =
        if (isHeavyBlock(week) && FitWorkout.bigMoves(workout).any { it.exerciseId == exerciseId }) HEAVY_REP_SHIFT else 0

    fun walkMinutes(week: Int): Int = minOf(40, 30 + 5 * ((week - 1) / 2))

    /** [workout] is the unchanged plan workout. Apply once. */
    fun apply(workout: Workout, week: Int): Adjusted {
        if (workout.id == Plan.inclineWalk.id) {
            val minutes = walkMinutes(week)
            if (minutes == 30) return Adjusted(workout, emptyList())
            val grown = workout.copy(minutes = minutes, blocks = workout.blocks.map { it.copy(seconds = minutes * 60) })
            return Adjusted(grown, listOf("The walk is $minutes minutes now."))
        }
        if (!workout.isStrength) return Adjusted(workout, emptyList())

        val changes = mutableListOf<String>()
        var blocks = workout.blocks
        if (week <= 2) {
            blocks = blocks.map { if (it.kind != Kind.CARDIO) it.copy(sets = minOf(it.sets, 2)) else it }
            changes += "Two sets of each move in your first two weeks."
        }
        if (isEasyWeek(week)) {
            blocks = blocks.map { if (it.kind != Kind.CARDIO) it.copy(sets = (it.sets + 1) / 2) else it }
            changes += "Easier week: about half the sets, same weights."
        }
        if (isHeavyBlock(week)) {
            val big = FitWorkout.bigMoves(workout).map { it.exerciseId }.toSet()
            blocks = blocks.map {
                if (it.exerciseId !in big) it else it.copy(
                    repsMin = it.repsMin + HEAVY_REP_SHIFT,
                    repsMax = if (it.repsMax > 0) it.repsMax + HEAVY_REP_SHIFT else 0,
                )
            }
            changes += "Big moves: 2 fewer reps this block, so the weights can go up."
        }
        return Adjusted(workout.copy(blocks = blocks), changes)
    }
}

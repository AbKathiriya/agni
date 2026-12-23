package com.akash.agni.ui.you

import com.akash.agni.data.GoalType
import kotlin.math.roundToInt

/** Rewards the app seeded before you named them. */
fun rewardName(title: String): String? = title.takeUnless { it.isBlank() || it.startsWith("Tap to") }

/**
 * The words for a goal. [amount] writes a stored value (kg, inches, days, workouts) in your unit.
 */
fun goalLine(type: GoalType, target: Double, amount: (GoalType, Double) -> String): String = when (type) {
    GoalType.WAIST_DOWN_IN -> "${amount(type, target)} off your waist"
    GoalType.WEIGHT_DOWN_KG -> "${amount(type, target)} down"
    GoalType.STREAK_DAYS -> "${target.roundToInt()}-day streak"
    GoalType.WORKOUTS -> "${target.roundToInt()} workouts"
}

/** What is left before a reward unlocks. */
fun toGo(type: GoalType, current: Double, target: Double, amount: (GoalType, Double) -> String): String {
    val left = (target - current).coerceAtLeast(0.0)
    return when (type) {
        GoalType.WAIST_DOWN_IN -> "${amount(type, left)} more off your waist"
        GoalType.WEIGHT_DOWN_KG -> "${amount(type, left)} to go"
        GoalType.STREAK_DAYS -> left.roundToInt().let { "$it more ${if (it == 1) "day" else "days"} on track" }
        GoalType.WORKOUTS -> left.roundToInt().let { "$it more ${if (it == 1) "workout" else "workouts"}" }
    }
}

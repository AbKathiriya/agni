package com.akash.agni.ui.adjust

import com.akash.agni.coach.Advice
import com.akash.agni.coach.AdviceKind
import com.akash.agni.coach.Energy
import com.akash.agni.coach.isStrength
import com.akash.agni.data.Block
import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.domain.TodayPlan

val MINUTE_CHOICES = listOf(20, 30, 45)

/** One line of the preview. */
data class Move(val name: String, val amount: String)

/** What the button at the bottom does. */
enum class AdjustAction { START, LOG, NONE }

data class AdjustUi(
    val kind: DayKind,
    val minutes: Int,
    val energy: Energy,
    /** "4 moves. Big ones first." */
    val heading: String,
    val moves: List<Move>,
    /** Why the coach gives something else than you asked for. */
    val note: String?,
    val action: AdjustAction,
    val button: String,
    val planValue: String,
)

/** The choice that matches what Today shows now, so that opening this screen changes nothing. */
fun startChoice(plan: TodayPlan): Pair<Int, Energy> {
    val length = plan.advice.workout?.minutes ?: MINUTE_CHOICES.last()
    val minutes = MINUTE_CHOICES.firstOrNull { length <= it } ?: MINUTE_CHOICES.last()
    return minutes to if (plan.advice.kind == AdviceKind.EASIER) Energy.TIRED else Energy.OKAY
}

fun adjustUi(today: DayKind, minutes: Int, energy: Energy, advice: Advice): AdjustUi {
    val w = advice.workout
    val moves = w?.blocks.orEmpty().map { Move(Exercises.byId[it.exerciseId]?.name ?: it.exerciseId, amount(it)) }
    val heading = when {
        w == null -> advice.headline
        !w.isStrength -> w.title
        else -> "${moves.size} moves. Big ones first."
    }
    // Asking for less time or saying you are tired explains itself; anything else the coach decides needs a reason.
    val surprise = when (advice.kind) {
        AdviceKind.PLANNED, AdviceKind.SHORT_TIME -> false
        AdviceKind.EASIER -> energy != Energy.TIRED
        else -> true
    }
    val note = if (!surprise) null else (listOf(advice.reason) + advice.changes).distinct().joinToString(" ")
    val action = when {
        w == null -> AdjustAction.NONE
        w.id == Plan.activity.id -> AdjustAction.LOG
        else -> AdjustAction.START
    }
    return AdjustUi(
        kind = w?.dayKind ?: today,
        minutes = minutes,
        energy = energy,
        heading = heading,
        moves = moves,
        note = note,
        action = action,
        button = when (action) {
            AdjustAction.START -> "Start, ${w!!.minutes} min"
            AdjustAction.LOG -> "Log activity"
            AdjustAction.NONE -> ""
        },
        planValue = advice.planValue,
    )
}

private fun amount(b: Block): String {
    val each = if (b.perSide) " each side" else ""
    return when (b.kind) {
        Kind.CARDIO -> "${b.seconds / 60} min"
        Kind.TIMED -> "${b.sets} × ${b.seconds} s$each"
        Kind.REPS -> "${b.sets} × " + (if (b.repsMax > b.repsMin) "${b.repsMin}–${b.repsMax}" else "${b.repsMin}") + each
    }
}

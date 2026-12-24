package com.akash.agni.wear.widget

import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.sync.WatchPlan
import com.akash.agni.wear.ui.dayKindOf
import com.akash.agni.wear.ui.todayOf
import com.akash.agni.wear.workout.workoutFor

/** What the widget says about today. No Android here, so that each case can be tested. */
sealed interface WidgetState {
    val kind: DayKind

    /** A workout or walk that waits for him. */
    data class Ready(override val kind: DayKind, val name: String, val minutes: Int, val planValue: String) : WidgetState

    data object Rest : WidgetState {
        override val kind = DayKind.REST
    }

    data class Done(override val kind: DayKind, val name: String) : WidgetState

    /** A workout runs, or was cut off and waits for Resume or Save. */
    data class Running(override val kind: DayKind, val title: String) : WidgetState

    /** Nothing from the phone yet, or only the plan of another day, which is never shown as today's. */
    data object NoPlan : WidgetState {
        override val kind = DayKind.REST
    }
}

/** The unfinished workout on the watch. */
data class Unfinished(val title: String, val planValue: String)

/** The last workout that was completed on this watch: when, and on which day (LocalDate.toEpochDay). */
data class Finished(val at: Long, val day: Long)

fun widgetState(plan: WatchPlan?, today: Long, unfinished: Unfinished?, finished: Finished?): WidgetState {
    if (unfinished != null) return WidgetState.Running(dayKindOf(unfinished.planValue), unfinished.title)
    if (plan == null || plan.day != today) return WidgetState.NoPlan
    val rest = plan.planValue == Plan.REST
    val planned = Plan.fromValue(plan.planValue)
    if (planned == null && !rest) return WidgetState.NoPlan
    val workout = planned?.let { todayOf(it, workoutFor(plan.planValue, plan) ?: it) }
    // The watch knows before the phone does. A plan sent later than the workout knows better (he may have
    // deleted the workout on the phone).
    val doneHere = finished != null && finished.day == today && plan.sentAt < finished.at
    return when {
        plan.doneToday || doneHere -> WidgetState.Done(workout?.kind ?: DayKind.REST, workout?.name ?: "Workout")
        workout == null -> WidgetState.Rest
        else -> WidgetState.Ready(workout.kind, workout.name, workout.minutes, plan.planValue)
    }
}

/** The words of the widget. [button] is null where there is nothing to press. */
data class Face(val title: String, val detail: String, val button: String?)

/** The small size has one line less, so the minutes move into the button. */
fun face(state: WidgetState, small: Boolean): Face = when (state) {
    is WidgetState.Ready ->
        if (small) Face(state.name, "", "Start · ${state.minutes} min")
        else Face(state.name, "${state.minutes} min", "Start")
    WidgetState.Rest -> Face("Rest day", "Recover well.", null)
    is WidgetState.Done -> Face("${state.name} done", "Nice work today.", null)
    is WidgetState.Running -> Face(state.title, if (small) "" else "In progress", "Open")
    WidgetState.NoPlan -> Face("No plan yet", if (small) "" else "Today's is on your phone.", "Open Agni")
}

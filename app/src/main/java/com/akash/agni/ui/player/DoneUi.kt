package com.akash.agni.ui.player

import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** How one of the last seven days went. */
enum class Mark { DONE, MISSED, QUIET }

data class DayMark(val label: String, val name: String, val kind: DayKind, val mark: Mark)

data class DoneUi(
    val kind: DayKind,
    val title: String,
    val text: String?,
    /** Value and name: "44" to "minutes". */
    val stats: List<Pair<String, String>>,
    val week: List<DayMark>,
    val button: String,
    /** Confetti and the cheer are for a workout that counts. */
    val completed: Boolean,
)

/** The numbers of the saved workout; a null or 0 one is left off the screen. */
data class Result(val minutes: Int, val sets: Int, val xp: Int, val avgHr: Int?, val completed: Boolean, val welcome: String? = null, val kcal: Int? = null)

/**
 * The last seven days, ending [today]. A rest day counts as kept, a planned day with no finished workout as
 * missed; days before your [first] workout are left quiet, since the app cannot know about them.
 */
fun weekMarks(today: LocalDate, done: Set<LocalDate>, first: LocalDate?, overrides: Map<Long, String>): List<DayMark> =
    (6L downTo 0L).map { back ->
        val day = today.minusDays(back)
        val planned = Plan.forDate(day, overrides)
        val mark = when {
            day in done -> Mark.DONE
            first == null || day < first -> Mark.QUIET
            planned == null -> Mark.DONE
            day == today -> Mark.QUIET
            else -> Mark.MISSED
        }
        DayMark(
            label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US),
            name = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US),
            kind = planned?.dayKind ?: if (day in done) DayKind.WALK else DayKind.REST,
            mark = mark,
        )
    }

private fun doneTitle(kind: DayKind) = when (kind) {
    DayKind.LEGS -> "Legs,\ndone."
    DayKind.UPPER -> "Upper,\ndone."
    DayKind.FULL -> "Body,\ndone."
    DayKind.WALK -> "Walk,\ndone."
    DayKind.REST -> "All\ndone."
}

fun doneUi(
    planValue: String,
    result: Result,
    todaySets: List<Past>,
    earlier: List<Past>,
    unit: WeightUnit,
    today: LocalDate,
    done: Set<LocalDate>,
    first: LocalDate?,
    overrides: Map<Long, String>,
): DoneUi {
    val kind = dayKindOf(planValue)
    val better = improvement(todaySets, earlier, unit)
    val next = nextWorkoutDay(today, overrides)
    return DoneUi(
        kind = kind,
        title = if (result.completed) doneTitle(kind) else "Part\ndone.",
        text = if (result.completed) result.welcome ?: better
        else "Those sets are saved. Half of the sets counts toward your streak." + better?.let { " $it" }.orEmpty(),
        stats = listOfNotNull(
            result.minutes.toString() to "minutes",
            result.sets.takeIf { it > 0 && kind != DayKind.WALK }?.let { it.toString() to if (it == 1) "set" else "sets" },
            result.avgHr?.let { it.toString() to "average pulse" },
            result.kcal?.takeIf { it > 0 }?.let { it.toString() to "active kcal" },
            result.xp.takeIf { it > 0 }?.let { "+$it" to "XP" },
        ),
        week = weekMarks(today, if (result.completed) done + today else done, first, overrides),
        button = next?.let { "See you " + if (it == today.plusDays(1).dayOfWeek) "tomorrow" else it.getDisplayName(TextStyle.FULL, Locale.US) }
            ?: "Back to today",
        completed = result.completed,
    )
}

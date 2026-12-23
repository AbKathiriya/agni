package com.akash.agni.ui.you

import com.akash.agni.data.DayKind
import com.akash.agni.domain.LiftSet
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- Month grid ----------

/** What is known about one day. */
data class DayInfo(
    /** The kind of the planned workout; [DayKind.REST] for a rest day. */
    val planned: DayKind,
    /** The kind of a finished workout on this day, or null when there is none. */
    val trained: DayKind? = null,
    val stepsMet: Boolean = false,
)

enum class TileState {
    /** Finished: filled with the day's color. */
    DONE,
    TODAY,
    /** A past day with a planned workout and none logged. */
    OPEN,
    UPCOMING,
    /** Before you started to use the app. */
    BEFORE,
}

data class Tile(val date: LocalDate, val kind: DayKind, val state: TileState, val spoken: String)

private val spokenDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.US)

/** The tiles of [month] in weeks from Monday; null fills the days of the neighbouring months. */
fun monthGrid(month: YearMonth, today: LocalDate, startDay: LocalDate, info: (LocalDate) -> DayInfo): List<Tile?> {
    val first = month.atDay(1)
    val lead: List<Tile?> = List(first.dayOfWeek.value - DayOfWeek.MONDAY.value) { null }
    val days: List<Tile?> = (1..month.lengthOfMonth()).map { tile(month.atDay(it), today, startDay, info(month.atDay(it))) }
    val cells = lead + days
    return cells + List((7 - cells.size % 7) % 7) { null }
}

fun tile(date: LocalDate, today: LocalDate, startDay: LocalDate, info: DayInfo): Tile {
    val day = date.format(spokenDay)
    fun of(kind: DayKind, state: TileState, what: String) = Tile(date, kind, state, "$day, $what")
    val kind = info.planned
    val label = kind.label.lowercase()
    val trained = info.trained
    return when {
        date > today -> of(kind, TileState.UPCOMING, "$label planned")
        trained != null -> of(trained, TileState.DONE, "${trained.label.lowercase()} done")
        date < startDay -> of(kind, TileState.BEFORE, "before you started")
        date == today -> of(kind, TileState.TODAY, "today, $label")
        kind == DayKind.REST -> of(kind, TileState.DONE, "rest day")
        kind == DayKind.WALK && info.stepsMet -> of(kind, TileState.DONE, "walk, step goal met")
        else -> of(kind, TileState.OPEN, "no workout")
    }
}

fun monthName(month: YearMonth, today: LocalDate): String {
    val name = month.format(DateTimeFormatter.ofPattern("MMMM", Locale.US))
    return if (month.year == today.year) name else "$name ${month.year}"
}

/** "12 workouts\nin December"; no zero in the headline on an empty month. */
fun monthTitle(count: Int, month: YearMonth, today: LocalDate): String = when (count) {
    0 -> "Your\n${monthName(month, today)}"
    1 -> "1 workout\nin ${monthName(month, today)}"
    else -> "$count workouts\nin ${monthName(month, today)}"
}

// ---------- Weight and measures ----------

enum class Period(val label: String, val days: Long) { W4("4 weeks", 28), M3("3 months", 92), ALL("All", Long.MAX_VALUE) }

/** [days] with a weigh-in: the day's weight and the average of the 14 days up to it. */
data class WeightPoint(val day: Long, val kg: Double, val average: Double)

/** Averages use all weigh-ins, also those before the period, so the line does not restart at its left edge. */
fun weightSeries(weighIns: List<Pair<Long, Double>>, today: Long, period: Period): List<WeightPoint> {
    val byDay = weighIns.groupBy({ it.first }, { it.second }).mapValues { it.value.average() }.toSortedMap()
    val points = byDay.map { (day, kg) ->
        WeightPoint(day, kg, byDay.subMap(day - 13, day + 1).values.average())
    }
    return if (period == Period.ALL) points else points.filter { it.day > today - period.days }
}

private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.US)
fun dateLabel(day: Long): String = LocalDate.ofEpochDay(day).format(shortDate)

/** One measurement and how it changed since the first check-in that had it. */
data class Measure(val label: String, val value: String, val detail: String)

/**
 * [values] are (day, stored value) oldest first. Null when there is none. [format] writes a value in your unit.
 * The words are the same for up and down: a change, not a grade.
 */
fun measure(label: String, values: List<Pair<Long, Double>>, format: (Double) -> String): Measure? {
    val last = values.lastOrNull() ?: return null
    val first = values.first()
    val change = last.second - first.second
    val since = dateLabel(first.first)
    val detail = when {
        values.size < 2 -> "$label, first check-in $since"
        format(kotlin.math.abs(change)) == format(0.0) -> "$label, no change since $since"
        change < 0 -> "$label, ${format(-change)} down since $since"
        else -> "$label, ${format(change)} up since $since"
    }
    return Measure(label, format(last.second), detail)
}

// ---------- Strength ----------

/** A main lift then and now. [then] and [now] are bar lengths, 0..1. */
data class Lift(val name: String, val text: String, val then: Float, val now: Float)

/**
 * The best set of the first and of the latest day of each lift in [ids] (in that order), for lifts logged with a
 * weight on two days or more.
 */
fun strengthProgress(sets: List<LiftSet>, ids: List<String>, name: (String) -> String, weight: (Double) -> String): List<Lift> {
    val byExercise = sets.filter { it.counts }.groupBy { it.exerciseId }
    return ids.mapNotNull { id ->
        val days = byExercise[id]?.groupBy { it.day }?.toSortedMap() ?: return@mapNotNull null
        if (days.size < 2) return@mapNotNull null
        fun best(l: List<LiftSet>) = l.maxWith(compareBy<LiftSet> { it.weightKg }.thenBy { it.reps })
        val first = best(days.getValue(days.firstKey()))
        val last = best(days.getValue(days.lastKey()))
        val top = maxOf(first.strength, last.strength) * 1.15
        Lift(
            name(id),
            "${weight(first.weightKg)} × ${first.reps} to ${weight(last.weightKg)} × ${last.reps}",
            (first.strength / top).toFloat(),
            (last.strength / top).toFloat(),
        )
    }
}

package com.akash.agni.ui.week

import com.akash.agni.coach.PastSession
import com.akash.agni.coach.Progression
import com.akash.agni.coach.UsualTime
import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Muscle
import com.akash.agni.data.Plan
import com.akash.agni.data.SetLog
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** One of the next seven days. */
data class DayRow(
    val date: LocalDate,
    val isToday: Boolean,
    /** What the schedule says, or null for rest. */
    val planned: Workout?,
    /** [planned] as it would start: this plan week's sets and reps (today: the coach's version). */
    val workout: Workout?,
    val title: String,
    /** The usual start time, only when it was learned from your own workouts. */
    val time: String?,
    val detail: String,
    /** "Done: 42 min, 310 kcal" once a workout is finished. */
    val done: String?,
) {
    val kind: DayKind get() = if (planned == null) DayKind.REST else workout?.dayKind ?: DayKind.REST
    val shortDay: String get() = date.format(shortFormat)
    /** A day with exercises the player can run; your own activity is logged instead. */
    val canStart get() = isToday && planned != null && planned.id != Plan.activity.id
}

private val shortFormat = DateTimeFormatter.ofPattern("EEE", Locale.US)
private val whenFormat = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.US)
private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.US)

/** "6:40", the way the design writes times. */
fun clockLabel(t: LocalTime) = "${(t.hour + 11) % 12 + 1}:${t.minute.toString().padStart(2, '0')}"

private fun Long.commas() = NumberFormat.getIntegerInstance(Locale.US).format(this)

private fun minutes(s: WorkoutSession) = ((s.endedAt - s.startedAt) / 60_000).coerceAtLeast(0)

/**
 * The next seven days from [today]. [advised] is the coach's workout for today, used when it is for the
 * same plan value, so that the list shows exactly what Start will run.
 */
fun weekRows(
    today: LocalDate,
    overrides: Map<Long, String>,
    planStart: LocalDate,
    past: List<PastSession>,
    todaySessions: List<WorkoutSession>,
    zone: ZoneId,
    advised: Pair<String, Workout>? = null,
    lastWeight: (String) -> String? = { null },
): List<DayRow> = (0L..6L).map { offset ->
    val date = today.plusDays(offset)
    val planned = Plan.forDate(date, overrides)
    val workout = planned?.let { p ->
        advised?.takeIf { offset == 0L && it.first == Plan.valueOf(p) }?.second
            ?: Progression.apply(p, Progression.week(planStart, date)).workout
    }
    val usual = if (planned == null) null else UsualTime.learn(date, past, zone)
    val done = todaySessions.filter { offset == 0L && it.completed }
    val moves = workout?.blocks?.size ?: 0
    var detail = when {
        workout == null -> "Recovery"
        workout.cardioOnly -> "${workout.minutes} min"
        else -> "${workout.minutes} min, $moves moves."
    }
    if (offset == 0L && workout != null) {
        workout.blocks.firstNotNullOfOrNull { b -> lastWeight(b.exerciseId)?.let { b.exercise.name to it } }
            ?.let { (name, weight) -> detail += " $name $weight last time." }
    }
    DayRow(
        date = date,
        isToday = offset == 0L,
        planned = planned,
        workout = workout,
        title = workout?.title ?: "Rest",
        time = usual?.takeIf { it.source != UsualTime.Source.CHOSEN }?.let { clockLabel(it.time) },
        detail = detail,
        done = if (done.isEmpty()) null else {
            val kcal = done.sumOf { it.kcal ?: 0.0 }.roundToInt()
            "Done: ${done.sumOf { minutes(it) }} min" + if (kcal > 0) ", $kcal kcal" else ""
        },
    )
}

/** Where you are in the plan, in one or two true sentences. */
fun planLine(planStart: LocalDate, today: LocalDate): String {
    val week = Progression.week(planStart, today)
    fun starts(w: Int) = planStart.plusDays((w - 1) * 7L).format(dayFormat)
    val nextEasy = (week / Progression.EASY_EVERY + 1) * Progression.EASY_EVERY
    val head = "Week $week of the plan."
    return when {
        week <= 2 -> "$head Two sets of each move until ${starts(3)}, then up to three."
        Progression.isEasyWeek(week) -> "$head An easier week: about half the sets, same weights."
        // Blocks 2, 4, ... use lower rep goals on the big moves.
        ((week - 1) / Progression.EASY_EVERY) % 2 == 1 ->
            "$head Big moves use 2 fewer reps, so the weights can go up. Easier week from ${starts(nextEasy)}."
        else -> "$head The next easier week starts ${starts(nextEasy)}."
    }
}

/** One exercise of a finished workout with its sets. */
data class SetGroup(val name: String, val lines: List<String>)

/** A workout in the list of recent ones. */
data class HistoryItem(
    val session: WorkoutSession,
    val title: String,
    val at: String,
    /** When, how long and whether it counts. */
    val summary: String,
    /** Calories, heart rate, steps, distance; only what is known. */
    val stats: String,
    val source: String,
    val sets: List<SetGroup>,
)

fun historyItems(sessions: List<WorkoutSession>, sets: List<SetLog>, zone: ZoneId, weight: (Double) -> String): List<HistoryItem> {
    val bySession = sets.groupBy { it.sessionId }
    return sessions.map { s ->
        val at = Instant.ofEpochMilli(s.startedAt).atZone(zone).format(whenFormat)
        val byHand = s.imported || s.workoutId == "manual"
        val status = when {
            byHand && s.completed -> "Counts for the day's plan"
            byHand -> "Logged"
            s.completed -> "Completed"
            else -> "Partial"
        }
        val stats = listOfNotNull(
            s.kcal?.let { "${it.roundToInt()} kcal" },
            s.avgHr?.let { "$it bpm average" },
            s.steps?.let { "${it.commas()} steps" },
            s.distanceM?.let { "%.1f km".format(Locale.US, it / 1000) },
        ).joinToString(" · ")
        HistoryItem(
            session = s,
            title = s.title,
            at = at,
            summary = "$at · ${minutes(s)} min · $status",
            stats = stats,
            source = when {
                s.imported -> "From ${s.source}"
                s.workoutId == "manual" -> "Logged by you"
                else -> "Done in Agni"
            },
            sets = bySession[s.id].orEmpty().groupBy { it.exerciseId }.map { (id, list) ->
                SetGroup(Exercises.byId[id]?.name ?: id, list.map { setLine(it, weight) })
            },
        )
    }
}

private fun setLine(s: SetLog, weight: (Double) -> String): String {
    val name = if (s.setIndex == 0) "Warm-up" else "Set ${s.setIndex}"
    val work = when {
        s.reps > 0 && s.weightKg > 0 -> "${weight(s.weightKg)} × ${s.reps}"
        s.reps > 0 -> "${s.reps} reps"
        s.seconds >= 120 -> "${s.seconds / 60} min"
        else -> "${s.seconds} s"
    }
    val left = when (val r = s.rir) {
        null -> ""
        4 -> ", 4 or more reps left"
        1 -> ", 1 rep left"
        else -> ", $r reps left"
    }
    return "$name: $work$left"
}

/** The exercises of one muscle group, for the library. */
data class LibraryGroup(val label: String, val kind: DayKind, val exercises: List<Pair<String, String>>)

/** Every exercise under its first muscle group. Your own activity is not an exercise with a guide. */
fun library(): List<LibraryGroup> {
    val all = Exercises.all.filter { it.id != "free_activity" }
    val groups = Muscle.entries.map { m ->
        val kind = when (m) {
            Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.GLUTES -> DayKind.LEGS
            Muscle.CORE -> DayKind.REST
            else -> DayKind.UPPER
        }
        LibraryGroup(m.label, kind, all.filter { e -> e.works.minByOrNull { it.ordinal } == m }.map { it.id to it.name })
    }
    val cardio = LibraryGroup("Cardio and warm-up", DayKind.WALK, all.filter { it.works.isEmpty() }.map { it.id to it.name })
    return (groups + cardio).filter { it.exercises.isNotEmpty() }
}

/** How a block reads in the day view: "2 × 8–10 each side". */
fun prescriptionLine(kind: Kind, sets: Int, repsMin: Int, repsMax: Int, seconds: Int, perSide: Boolean): String {
    val side = if (perSide) " each side" else ""
    return when (kind) {
        Kind.REPS -> "$sets × " + (if (repsMax > repsMin) "$repsMin–$repsMax" else "$repsMin") + side
        Kind.TIMED -> "$sets × $seconds s$side"
        Kind.CARDIO -> "${seconds / 60} min"
    }
}

/**
 * The gym coach: pure rules that turn past workouts into a usual start time, advice for today, alerts, weights and
 * plan changes. No Android, database or clock calls here: the caller passes everything in, so tests can too.
 */
package com.akash.agni.coach

import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.Muscle
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class SessionKind {
    STRENGTH, CARDIO, OTHER;

    companion object {
        /** For Agni's own workouts. For an imported one, decide from its Health Connect exercise type. */
        fun of(workoutId: String): SessionKind = when (val w = Plan.byId[workoutId]) {
            null -> OTHER
            else -> if (w.isStrength) STRENGTH else CARDIO
        }
    }
}

val Workout.isStrength: Boolean get() = dayKind == DayKind.LEGS || dayKind == DayKind.UPPER || dayKind == DayKind.FULL

/** One logged set. [setIndex] 0 is the warm-up set and never counts. [rir] is "how many more could you do?", 0..4. */
data class SetDone(
    val exerciseId: String,
    val setIndex: Int,
    val reps: Int = 0,
    val weightKg: Double = 0.0,
    val seconds: Int = 0,
    val rir: Int? = null,
) {
    val isReal: Boolean get() = setIndex > 0 && (reps > 0 || seconds > 0)
}

/** A workout that happened. [day] is the date the app files it under; [completed] means it was finished. */
data class PastSession(
    val day: LocalDate,
    val workoutId: String,
    val kind: SessionKind,
    val startedAt: Instant,
    val endedAt: Instant,
    val sets: List<SetDone> = emptyList(),
    val completed: Boolean = true,
    /** Recorded by another app. A walk that a watch noticed by itself is such a session. */
    val imported: Boolean = false,
)

/** A night owl's 00:30 workout still belongs to the evening before (judgement). */
const val DAY_STARTS_HOUR = 4

fun gymDay(at: Instant, zone: ZoneId): LocalDate =
    at.atZone(zone).toLocalDateTime().minusHours(DAY_STARTS_HOUR.toLong()).toLocalDate()

/** A muscle counts as worked from this many real sets (judgement). */
const val SETS_THAT_COUNT = 2

/** Core recovers fast and is in most workouts, so it never blocks a day. */
val Workout.restingMuscles: Set<Muscle> get() = works - Muscle.CORE

/** Muscles (without core) that got real sets in these sessions, from what was logged, not from workout titles. */
fun workedMuscles(sessions: List<PastSession>): Set<Muscle> =
    sessions.flatMap { it.sets }.filter { it.isReal }
        .flatMap { s -> Exercises.byId[s.exerciseId]?.works.orEmpty() - Muscle.CORE }
        .groupingBy { it }.eachCount().filterValues { it >= SETS_THAT_COUNT }.keys

internal fun DayOfWeek.label(): String = getDisplayName(TextStyle.FULL, Locale.US)

/** 18:40 -> "6:40". */
internal fun LocalTime.label(): String = "${(hour + 11) % 12 + 1}:${minute.toString().padStart(2, '0')}"

/** 18:40 -> "6:40 pm", where the text alone does not say which half of the day it is. */
internal fun LocalTime.fullLabel(): String = label() + if (hour < 12) " am" else " pm"

/** "today", "yesterday", "Friday" or "12 days ago". */
internal fun ago(day: LocalDate, today: LocalDate): String = when (val n = ChronoUnit.DAYS.between(day, today)) {
    0L -> "today"
    1L -> "yesterday"
    in 2L..6L -> "on " + day.dayOfWeek.label()
    else -> "$n days ago"
}

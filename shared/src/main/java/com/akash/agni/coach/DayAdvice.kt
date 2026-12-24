package com.akash.agni.coach

import com.akash.agni.data.Block
import com.akash.agni.data.DayKind
import com.akash.agni.data.Kind
import com.akash.agni.data.Muscle
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What the coach knows about one day. Leave anything unknown at its default: nothing is guessed. */
data class AdviceInput(
    val date: LocalDate,
    /** `Plan.forDate(date, overrides)`; null = rest day. */
    val planned: Workout?,
    val sessions: List<PastSession>,
    val zone: ZoneId,
    /** When you would train: now, or your usual time. Rest hours are counted up to this. */
    val at: LocalTime = UsualTime.DEFAULT,
    val sleepHours: Double? = null,
    val energy: Energy? = null,
    val painAreas: Set<String> = emptySet(),
    /** What the form guide allows with these areas. Null = not known, and then pain means rest. */
    val painLimits: PainLimits? = null,
    val sick: Boolean = false,
    val minutesAvailable: Int? = null,
    val planWeek: Int = 3,
    /** Used to find missed days: `{ Plan.forDate(it, overrides) }`. */
    val planFor: (LocalDate) -> Workout? = { Plan.forDate(it, emptyMap()) },
    /** The latest strength day before [date], also when it is older than [sessions] reach. */
    val lastStrength: LocalDate? = null,
)

enum class AdviceKind {
    DONE, REST_DAY, PAIN, SHORT_SLEEP, OTHER_MUSCLES, COMEBACK, EASIER, SHORT_TIME, MISSED, PLANNED,
}

data class Advice(
    /** The workout to do, already adjusted, or null for no workout. */
    val workout: Workout?,
    /** What the day is, for the plan overrides (`Plan.valueOf`). For DONE it stays the planned day. */
    val planValue: String,
    val kind: AdviceKind,
    /** Two or three words for the poster. */
    val headline: String,
    val reason: String,
    val changes: List<String> = emptyList(),
    /** The latest strength day of the last 3 days that is still open. */
    val missed: LocalDate? = null,
    /** For the weights of whatever you lift today, on the phone and the watch. */
    val ease: Ease = Ease.NORMAL,
)

/** Today's recommendation: the first rule that applies wins. The limits are a judgement; no study gives them. */
object DayAdvice {
    const val VERY_SHORT_SLEEP = 5.0
    const val SHORT_SLEEP = 6.0
    /**
     * The plan says 48 hours. 40 are used: Wednesday evening to Friday evening is often a bit under 48, and
     * the plan itself trains the upper body on both.
     */
    const val REST_HOURS = 40L
    const val COMEBACK_DAYS = 10
    const val MISSED_DAYS = 3
    const val LITTLE_TIME_MINUTES = 30
    private const val EASY_WALK_MINUTES = 25

    private val strength = listOf(Plan.lowerCore, Plan.upperConditioning, Plan.fullBody)

    /** Muscles that had real sets in the [REST_HOURS] before [at] on [date]. */
    fun tiredMuscles(sessions: List<PastSession>, date: LocalDate, at: LocalTime, zone: ZoneId): Set<Muscle> {
        val now = date.atTime(at).atZone(zone).toInstant()
        val from = now.minus(Duration.ofHours(REST_HOURS))
        // A session on the same date counts even if it ended after [at].
        return workedMuscles(sessions.filter { it.endedAt > from && it.day <= date })
    }

    fun advise(input: AdviceInput): Advice = withPain(input).copy(ease = ease(input))

    private fun ease(input: AdviceInput): Ease {
        val trained = input.sessions.any { it.day == input.date && it.completed && it.kind == SessionKind.STRENGTH }
        val away = daysAway(input)
        val sleep = input.sleepHours
        return when {
            !trained && away != null && away >= COMEBACK_DAYS -> Ease.STEP_DOWN
            (sleep != null && sleep < SHORT_SLEEP) || input.energy == Energy.TIRED -> Ease.HOLD
            else -> Ease.NORMAL
        }
    }

    /** Days since your last strength workout before today; null when you have none. */
    private fun daysAway(input: AdviceInput): Long? {
        val recent = input.sessions.filter { it.day < input.date && it.kind == SessionKind.STRENGTH }.maxOfOrNull { it.day }
        val last = listOfNotNull(recent, input.lastStrength?.takeIf { it < input.date }).maxOrNull() ?: return null
        return ChronoUnit.DAYS.between(last, input.date)
    }

    private fun withPain(input: AdviceInput): Advice {
        val limits = input.painLimits
        if (input.painAreas.isEmpty() || limits == null) return choose(input)
        return aroundPain(input, choose(input.copy(painAreas = emptySet(), painLimits = null)), limits)
    }

    /** The day's advice without the moves that load what hurts; else a walk that is allowed; else rest. */
    private fun aroundPain(input: AdviceInput, advice: Advice, limits: PainLimits): Advice {
        val workout = advice.workout ?: return advice
        val doctor = if (limits.old.isEmpty()) null else PainRules.doctor(limits.old)
        val fitted = PainRules.fit(workout, limits)
        if (fitted == workout) return if (doctor == null) advice else advice.copy(reason = "$doctor ${advice.reason}")
        fun reason(then: String) = doctor ?: "${PainRules.hurts(input.painAreas)} $then"
        if (fitted != null) {
            val names = fitted.blocks.mapTo(mutableSetOf()) { it.exerciseId }
            val gone = workout.blocks.filter { it.exerciseId !in names }.map { it.exercise.name.lowercase() }
            return advice.copy(
                workout = fitted, kind = AdviceKind.PAIN, headline = "Go gently.",
                reason = reason("Moves that load it are left out."),
                changes = if (gone.isEmpty()) advice.changes else listOf("Not today: ${gone.joinToString(", ")}."),
            )
        }
        val walk = listOf(walk(EASY_WALK_MINUTES, "Easy walk"), Plan.longWalk)
            .firstNotNullOfOrNull { PainRules.fit(it, limits) }
            ?: return advice.copy(
                workout = null, planValue = Plan.REST, kind = AdviceKind.PAIN, headline = "Rest well.",
                reason = reason("Rest it today."), changes = emptyList(),
            )
        return advice.copy(
            workout = walk, planValue = Plan.valueOf(walk), kind = AdviceKind.PAIN, headline = "Just walk.",
            reason = reason("Walk at an easy pace."), changes = listOf("A walk instead of ${workout.title}."),
        )
    }

    private fun choose(input: AdviceInput): Advice {
        val date = input.date
        val planned = input.planned
        val before = input.sessions.filter { it.day < date }
        val today = input.sessions.filter { it.day == date && it.completed }
        val tired = tiredMuscles(input.sessions, date, input.at, input.zone)
        fun rested(w: Workout) = w.restingMuscles.none { it in tired }
        val missed = missed(input)
        val missedDay = missed?.first

        fun rest(kind: AdviceKind, headline: String, reason: String) =
            Advice(null, Plan.REST, kind, headline, reason, missed = missedDay)

        if (today.any { it.kind == SessionKind.STRENGTH } || (planned?.cardioOnly == true && today.isNotEmpty()))
            return Advice(null, Plan.valueOf(planned), AdviceKind.DONE, "Done for today.", "You already trained today.", missed = missedDay)

        if (input.sick) return rest(AdviceKind.PAIN, "Rest well.", "You feel sick. Rest and drink water.")
        if (input.painAreas.isNotEmpty()) return rest(
            AdviceKind.PAIN, "Rest well.",
            "You reported pain: ${input.painAreas.sorted().joinToString(", ")}. See a doctor if it stays.",
        )

        val sleep = input.sleepHours
        if (sleep != null && sleep < VERY_SHORT_SLEEP) {
            if (planned == null) return rest(AdviceKind.REST_DAY, "Rest well.", "Rest day. ${slept(sleep)}")
            val minutes = (input.minutesAvailable ?: EASY_WALK_MINUTES).coerceIn(10, EASY_WALK_MINUTES)
            val walk = walk(minutes, "Easy walk")
            return Advice(
                walk, Plan.valueOf(walk), AdviceKind.SHORT_SLEEP, "Just walk.", "${slept(sleep)} Walk at an easy pace.",
                listOf("An easy $minutes-minute walk instead of ${planned.title}."), missedDay,
            )
        }

        if (planned == null) return rest(
            AdviceKind.REST_DAY, "Rest well.",
            if (missed != null) "Rest day. ${missed.first.dayOfWeek.label()}'s workout can wait." else "Rest day. Muscles grow when you rest.",
        )

        // Rule 3: the planned workout uses muscles that have not rested.
        if (planned.isStrength && !rested(planned)) {
            val busy = planned.restingMuscles.filter { it in tired }
            val names = busy.sorted().map { it.label.lowercase() }
            val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + " and " + names.last()
            val why = "${list.replaceFirstChar(Char::uppercase)} worked " +
                "${lastWorked(before + today, busy.toSet(), date)}."
            val other = strength.filter { rested(it) }
                .minByOrNull { w -> before.filter { it.workoutId == w.id }.maxOfOrNull { it.day }?.toEpochDay() ?: 0L }
            val pick = other ?: walk(30, Plan.inclineWalk.title)
            val built = adjust(input, pick)
            return Advice(
                built.workout, Plan.valueOf(built.workout), AdviceKind.OTHER_MUSCLES,
                if (other != null) ready(other) else "Just walk.",
                "$why ${if (other != null) "Train the rest today." else "Give them a day."}",
                listOf("${pick.title} instead of ${planned.title}.") + built.changes, missedDay,
            )
        }

        // The strength workout that rules 4 and 7 work with.
        val open = missed?.second?.takeIf(::rested)
        val away = daysAway(input)
        if (away != null && away >= COMEBACK_DAYS) {
            val target = if (planned.isStrength) planned else open
            if (target != null) {
                val built = adjust(input, target)
                val lighter = built.workout.copy(
                    blocks = built.workout.blocks.map { if (it.kind != Kind.CARDIO) it.copy(sets = minOf(it.sets, 2)) else it },
                )
                return Advice(
                    lighter, Plan.valueOf(target), AdviceKind.COMEBACK, "Ease back in.",
                    "Your last strength workout was $away days ago.",
                    listOf("Two sets of each move. Use a bit less weight.") + built.changes, missedDay,
                )
            }
        }

        val short = sleep != null && sleep < SHORT_SLEEP
        if (short || input.energy == Energy.TIRED) {
            val built = adjust(input, planned, Energy.TIRED)
            val usual = adjust(input, planned, Energy.OKAY)
            val fewer = built.workout.blocks.sumOf { it.sets } < usual.workout.blocks.sumOf { it.sets }
            val how = if (planned.isStrength) "Keep the weights." else "Take it easy."
            return Advice(
                built.workout, Plan.valueOf(planned), AdviceKind.EASIER, "Go lighter.",
                "${if (short) slept(sleep!!) else "You are tired."} $how",
                (if (fewer) listOf("One set less.") else emptyList()) + built.changes, missedDay,
            )
        }

        val minutes = input.minutesAvailable
        if (minutes != null && minutes <= LITTLE_TIME_MINUTES) {
            val target = if (planned.isStrength) planned else open ?: planned
            val built = adjust(input, target)
            return Advice(
                built.workout, Plan.valueOf(target), AdviceKind.SHORT_TIME, "Short and sharp.",
                "You have $minutes minutes. The big moves fit.", built.changes, missedDay,
            )
        }

        if (open != null && open.id != planned.id) {
            val built = adjust(input, open)
            val day = missed.first.dayOfWeek.label()
            return Advice(
                built.workout, Plan.valueOf(open), AdviceKind.MISSED, ready(open),
                listOfNotNull("$day's workout is still open.", sleep?.let(::slept)).joinToString(" "),
                listOf("${open.title} instead of ${planned.title}.") + built.changes, missedDay,
            )
        }

        val built = adjust(input, planned)
        val facts = buildList {
            if (planned.isStrength) {
                val last = lastWorked(before, planned.restingMuscles, date)
                if (last != null) add("${planned.dayKind.label} last worked $last.")
            }
            if (sleep != null) add(slept(sleep))
        }
        return Advice(
            built.workout, Plan.valueOf(planned), AdviceKind.PLANNED, ready(planned),
            facts.joinToString(" ").ifEmpty { "It is on your plan for ${date.dayOfWeek.label()}." },
            built.changes, missedDay,
        )
    }

    /** Plan progression first, then the energy and the time of today. */
    private fun adjust(input: AdviceInput, w: Workout, energy: Energy? = input.energy): Progression.Adjusted {
        val grown = Progression.apply(w, input.planWeek)
        val changes = grown.changes.toMutableList()
        val e = energy ?: Energy.OKAY
        var out = grown.workout
        // With no time limit (600 minutes) only the energy changes the sets.
        if (e != Energy.OKAY && out.isStrength) out = FitWorkout.fit(out, 600, e).copy(title = w.title)
        val minutes = input.minutesAvailable
        val length = if (out.cardioOnly) out.minutes else (FitWorkout.seconds(out) + 59) / 60
        if (minutes != null && length > minutes) {
            // Under half an hour only the 20 minute version makes sense.
            val target = if (minutes in 20 until LITTLE_TIME_MINUTES) 20 else maxOf(minutes, 10)
            out = FitWorkout.fit(grown.workout, target, e)
            changes += "Cut to ${out.minutes} minutes."
        } else {
            // The plan's round number can be longer than the time you have although the estimate fits.
            if (minutes != null && out.minutes > minutes) out = out.copy(minutes = length)
            if (e == Energy.STRONG && out.isStrength) changes += "One more set on the first two moves."
        }
        return Progression.Adjusted(out, changes)
    }

    /**
     * The latest planned strength day in the last [MISSED_DAYS] days with no strength workout, and not done since.
     * Days before your first recorded workout don't count: the app can't know about them.
     */
    private fun missed(input: AdviceInput): Pair<LocalDate, Workout>? {
        val first = input.sessions.minOfOrNull { it.day } ?: return null
        return (1..MISSED_DAYS).asSequence().map { input.date.minusDays(it.toLong()) }
            .filter { it >= first }
            .mapNotNull { d -> input.planFor(d)?.takeIf { it.isStrength }?.let { d to it } }
            .firstOrNull { (d, w) ->
                input.sessions.none {
                    it.kind == SessionKind.STRENGTH && it.day <= input.date && (it.day == d || (it.day > d && it.workoutId == w.id))
                }
            }
    }

    private fun lastWorked(sessions: List<PastSession>, muscles: Set<Muscle>, today: LocalDate): String? =
        sessions.filter { s -> workedMuscles(listOf(s)).any { it in muscles } }
            .maxOfOrNull { it.day }?.let { ago(it, today) }

    private fun slept(hours: Double): String {
        val h = Math.round(hours * 10) / 10.0
        return "You slept ${if (h % 1.0 == 0.0) h.toInt().toString() else h.toString()} hours."
    }

    private fun ready(w: Workout): String = when (w.dayKind) {
        DayKind.LEGS -> "Legs are ready."
        DayKind.UPPER -> "Time to pull."
        DayKind.FULL -> "Whole body day."
        DayKind.WALK -> if (w.id == Plan.activity.id) "Go and play." else "Just walk."
        DayKind.REST -> "Rest well."
    }

    private fun walk(minutes: Int, title: String): Workout = Plan.inclineWalk.copy(
        title = title, minutes = minutes,
        blocks = listOf(Block("incline_walk", Kind.CARDIO, sets = 1, seconds = minutes * 60, restSec = 0)),
    )
}

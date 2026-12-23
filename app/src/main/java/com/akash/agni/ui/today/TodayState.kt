package com.akash.agni.ui.today

import com.akash.agni.coach.AdviceKind
import com.akash.agni.coach.FitWorkout
import com.akash.agni.coach.UsualTime
import com.akash.agni.coach.isStrength
import com.akash.agni.data.DayKind
import com.akash.agni.data.DayRecord
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import com.akash.agni.domain.ActivityImporter
import com.akash.agni.domain.DayRules
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Tip
import com.akash.agni.domain.TodayPlan
import com.akash.agni.domain.pastSessions
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.ui.poster.DayState
import com.akash.agni.ui.poster.WeekDay
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the Today poster is for right now. It decides the buttons. */
enum class TodayMode { WORKOUT, ACTIVITY, REST, DONE, RESUME, UNSAVED }

/** Today below the white sheet's first screen. A null line is unknown or empty, so it is left out. */
data class TodayMore(
    val eaten: String,
    val protein: String,
    val proteinDetail: String,
    val steps: String?,
    val stepsDetail: String?,
    val bank: String,
    val treat: String,
    val treatProgress: Float,
    val streak: String?,
    val freezes: String,
    val tip: Tip?,
)

data class TodayUi(
    val kind: DayKind,
    val mode: TodayMode,
    val day: String,
    val title: String,
    val reason: String,
    /** The main button; null when the day is done. */
    val primary: String?,
    /** What the player opens. */
    val planValue: String,
    /** The move the athlete shows; null = the picture of the kind of day. */
    val heroExercise: String?,
    val heroDescription: String,
    val foodAmount: String,
    val foodCaption: String,
    val week: List<WeekDay>,
    val more: TodayMore,
    val connectHealth: Boolean,
    /** Of the running workout, for the question before it is thrown away. */
    val setsDone: Int = 0,
    /** The name offered when you log an activity, and the weight for its calories. */
    val activityName: String = "Badminton",
    val weightKg: Double = 0.0,
)

/** Everything Today is made from. All of it is real data; unknown things are null or empty. */
data class TodayData(
    val plan: TodayPlan,
    val snap: Snapshot,
    /** The stored workout, running or not yet saved. */
    val session: Session? = null,
    val saveFailed: Boolean = false,
    /** The workouts of the last 8 weeks, up to today. */
    val sessions: List<WorkoutSession> = emptyList(),
    val records: List<DayRecord> = emptyList(),
    val steps: Long? = null,
    val burnedKcal: Double? = null,
    val tips: List<Tip> = emptyList(),
    val connected: Boolean = true,
    val zone: ZoneId = ZoneId.systemDefault(),
)

fun todayUi(d: TodayData): TodayUi {
    val plan = d.plan
    val date = plan.date
    val advice = plan.advice
    val workout = advice.workout
    // A workout that is being saved is not offered again; only one that could not be saved.
    val session = d.session?.takeIf { it.phase != Phase.DONE || d.saveFailed }
    val doneToday = d.sessions.filter { it.day == date.toEpochDay() && it.completed }

    val mode = when {
        session != null && session.phase == Phase.DONE -> TodayMode.UNSAVED
        session != null -> TodayMode.RESUME
        advice.kind == AdviceKind.DONE -> TodayMode.DONE
        workout == null -> TodayMode.REST
        workout.id == Plan.activity.id -> TodayMode.ACTIVITY
        else -> TodayMode.WORKOUT
    }
    val main = doneToday.firstOrNull { Plan.byId[it.workoutId]?.isStrength == true } ?: doneToday.firstOrNull()
    val kind = when (mode) {
        TodayMode.RESUME, TodayMode.UNSAVED -> Plan.fromValue(session!!.planValue)?.dayKind ?: DayKind.WALK
        TodayMode.DONE -> main?.let { kindOf(it, plan.planned) } ?: plan.planned?.dayKind ?: DayKind.REST
        else -> plan.kind
    }

    val title = when (mode) {
        TodayMode.RESUME -> "Mid\nworkout."
        TodayMode.UNSAVED -> "Not saved\nyet."
        TodayMode.DONE -> doneTitle(main)
        else -> twoLines(advice.headline)
    }
    val reason = when (mode) {
        TodayMode.RESUME -> stoppedAt(session!!)
        TodayMode.UNSAVED -> "${sets(session!!.setsDone)} done. They are still on your phone."
        TodayMode.DONE -> listOfNotNull(
            main?.let { minutes(it) }?.let { "$it minutes today." },
            nextUp(d),
        ).joinToString(" ").ifEmpty { advice.reason }
        TodayMode.REST -> if (advice.kind == AdviceKind.REST_DAY) restReason(d) else
            listOfNotNull(advice.reason, nextUp(d)).joinToString(" ")
        else -> advice.reason
    }

    val hero = when (mode) {
        TodayMode.WORKOUT -> workout?.takeIf { it.isStrength }?.let { FitWorkout.bigMoves(it).firstOrNull()?.exerciseId }
        TodayMode.RESUME -> session!!.shownBlock.takeIf { it.kind != Kind.CARDIO }?.exerciseId
        else -> null
    }
    val heroDescription = when {
        hero != null -> "A man doing this move: ${Exercises.byId[hero]?.name ?: kind.label}"
        mode == TodayMode.DONE -> "A man with both arms up"
        kind == DayKind.REST -> "A man sitting on the floor and resting"
        kind == DayKind.WALK -> "A man walking"
        else -> "A man training"
    }

    val s = d.snap
    return TodayUi(
        kind = kind,
        mode = mode,
        day = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US),
        title = title,
        reason = reason,
        primary = when (mode) {
            TodayMode.WORKOUT -> "Start, ${workout!!.minutes} min"
            TodayMode.ACTIVITY -> "Log activity"
            TodayMode.REST -> "Plan next week"
            TodayMode.DONE -> null
            TodayMode.RESUME -> "Resume workout"
            TodayMode.UNSAVED -> "Try to save again"
        },
        planValue = session?.planValue ?: advice.planValue,
        heroExercise = hero,
        heroDescription = heroDescription,
        foodAmount = number(abs(s.left)),
        foodCaption = if (s.left < 0) "kcal over today" else "kcal left today",
        week = weekStrip(d, kind),
        more = more(d),
        connectHealth = !d.connected,
        setsDone = session?.setsDone ?: 0,
        activityName = workout?.takeIf { it.id == Plan.activity.id }?.title ?: "Badminton",
        weightKg = s.currentWeight,
    )
}

/** Breaks a headline where the longer of the two lines is shortest: "Legs are\nready." */
internal fun twoLines(text: String): String {
    val words = text.split(' ')
    if (words.size < 2) return text
    return (1 until words.size)
        .map { words.take(it).joinToString(" ") to words.drop(it).joinToString(" ") }
        .minBy { maxOf(it.first.length, it.second.length) }
        .let { "${it.first}\n${it.second}" }
}

private fun number(n: Int) = String.format(Locale.US, "%,d", n)

private fun sets(n: Int) = if (n == 1) "1 set" else "$n sets"

private fun minutes(s: WorkoutSession) = ((s.endedAt - s.startedAt) / 60_000).toInt().takeIf { it > 0 }

/** The kind of day a finished workout was. An imported one has no plan of its own. */
private fun kindOf(s: WorkoutSession, planned: Workout?): DayKind = Plan.byId[s.workoutId]?.dayKind
    ?: if (s.exerciseType in ActivityImporter.strengthTypes) planned?.takeIf { it.isStrength }?.dayKind ?: DayKind.FULL
    else DayKind.WALK

private fun doneTitle(main: WorkoutSession?): String = when (main?.let { Plan.byId[it.workoutId]?.dayKind }) {
    DayKind.LEGS -> "Legs,\ndone."
    DayKind.UPPER -> "Upper,\ndone."
    DayKind.FULL -> "Whole body,\ndone."
    DayKind.WALK -> if (main.workoutId == Plan.activity.id) "Done for\ntoday." else "Walk,\ndone."
    else -> "Done for\ntoday."
}

private fun stoppedAt(s: Session): String {
    val block = s.shownBlock
    val name = (Exercises.byId[block.exerciseId]?.name ?: s.title).replaceFirstChar { it.lowercase() }
    val set = if (s.phase == Phase.REST) s.nextSet else s.set
    val where = when {
        block.kind == Kind.CARDIO -> "You stopped in the $name."
        set == 0 -> "You stopped at the warm-up set of $name."
        else -> "You stopped at set $set of ${block.sets} of $name."
    }
    return if (s.setsDone > 0) "$where ${sets(s.setsDone)} done." else where
}

private fun restReason(d: TodayData): String {
    val date = d.plan.date
    val monday = date.minusDays((date.dayOfWeek.value - 1).toLong()).toEpochDay()
    val days = d.sessions.filter { it.completed && it.day in monday..date.toEpochDay() }.map { it.day }.distinct().size
    val first = when (days) {
        0 -> "Muscles grow when you rest."
        1 -> "1 day done this week."
        else -> "$days days done this week."
    }
    return listOfNotNull(first, nextUp(d)).joinToString(" ")
}

/** "Next up: legs, tomorrow at 6:40." The time is left out until your own workouts show one. */
internal fun nextUp(d: TodayData): String? {
    val date = d.plan.date
    val (day, workout) = (1L..7L).asSequence().map { date.plusDays(it) }
        .mapNotNull { day -> Plan.forDate(day, d.snap.settings.planOverrides)?.let { day to it } }
        .firstOrNull() ?: return null
    val name = if (workout.isStrength) workout.dayKind.label.lowercase() else workout.title.lowercase()
    val whenText = if (day == date.plusDays(1)) "tomorrow" else "on " + day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
    val usual = UsualTime.learn(day, pastSessions(d.sessions, emptyList()), d.zone)
    val at = if (usual.source == UsualTime.Source.CHOSEN) "" else
        " at ${(usual.time.hour + 11) % 12 + 1}:${usual.time.minute.toString().padStart(2, '0')}"
    return "Next up: $name, $whenText$at."
}

/** The last 7 days, today last. A day counts like it does for the streak; a missed one is only marked quietly. */
private fun weekStrip(d: TodayData, todayKind: DayKind): List<WeekDay> {
    val today = d.plan.date
    val settings = d.snap.settings
    val records = d.records.associateBy { it.day }
    return (6L downTo 0L).map { back ->
        val date: LocalDate = today.minusDays(back)
        val epoch = date.toEpochDay()
        val record = records[epoch]
        val changes = if (back > 0 && record != null) mapOf(epoch to record.planValue) else settings.planOverrides
        val planned = Plan.forDate(date, changes)
        val sessions = d.sessions.filter { it.day == epoch && it.completed }
        val done = sessions.firstOrNull { Plan.byId[it.workoutId]?.isStrength == true } ?: sessions.firstOrNull()
        val walkDay = planned?.id == Plan.inclineWalk.id || planned?.id == Plan.longWalk.id
        val state = when {
            done != null -> DayState.DONE
            back == 0L -> DayState.TODAY
            epoch < settings.startDay -> DayState.UPCOMING
            DayRules.trained(planned == null, walkDay, false, record?.stepsMet) -> DayState.DONE
            else -> DayState.MISSED
        }
        val kind = when {
            done != null -> kindOf(done, planned)
            back == 0L -> todayKind
            else -> planned?.dayKind ?: DayKind.REST
        }
        WeekDay(
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US),
            date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US),
            kind, state,
        )
    }
}

private fun more(d: TodayData): TodayMore {
    val s = d.snap
    val settings = s.settings
    // Shown burn never drops below what today's logged workouts burned.
    val burned = maxOf(d.burnedKcal ?: 0.0, s.todayWorkoutKcal).roundToInt()
    val need = settings.treatKcal - s.bank
    return TodayMore(
        eaten = "${number(s.eaten.roundToInt())} of ${number(s.target)} kcal eaten" +
            if (burned > 0) ", ${number(burned)} burned" else "",
        protein = "${s.protein.roundToInt()} g",
        proteinDetail = "protein of ${settings.proteinTarget} g",
        steps = d.steps?.let { number(it.toInt()) },
        stepsDetail = d.steps?.let { "steps of ${number(settings.stepGoal)}" },
        bank = if (s.bank >= 0) "${number(s.bank)} kcal saved this week" else "${number(-s.bank)} kcal over this week",
        treat = if (need <= 0) "Your ${settings.treatName} is earned. Enjoy it."
        else "${number(need)} kcal more this week earns ${settings.treatName}.",
        treatProgress = s.treatProgress,
        streak = s.streak.takeIf { it > 0 }?.let { "$it-day streak" },
        freezes = if (s.freezes == 1) "1 streak freeze saved" else "${s.freezes} streak freezes saved",
        tip = d.tips.minByOrNull { it.priority },
    )
}

package com.akash.agni.domain

import com.akash.agni.coach.Advice
import com.akash.agni.coach.AdviceInput
import com.akash.agni.coach.DayAdvice
import com.akash.agni.coach.Energy
import com.akash.agni.coach.PainLimits
import com.akash.agni.coach.PainRules
import com.akash.agni.coach.PastSession
import com.akash.agni.coach.Progression
import com.akash.agni.coach.SessionKind
import com.akash.agni.coach.SetDone
import com.akash.agni.coach.UsualTime
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.CoachSettings
import com.akash.agni.data.DayKind
import com.akash.agni.data.Guide
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.PainReport
import com.akash.agni.data.Plan
import com.akash.agni.data.SetLog
import com.akash.agni.data.Settings
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Today as the coach sees it: the one source for Today, Adjust, the alert, the widgets and the watch. */
data class TodayPlan(
    val date: LocalDate,
    /** The weekly plan with your changes, before the coach looked at it. null = rest day. */
    val planned: Workout?,
    /** What to do now. Its workout is already adjusted: start exactly these blocks. */
    val advice: Advice,
    val usual: UsualTime,
    val doneToday: Boolean,
    /** Week 1, 2, ... of the exercise plan. */
    val week: Int,
) {
    /** Color, figure and wording of the day. */
    val kind: DayKind get() = advice.workout?.dayKind ?: DayKind.REST
}

/** What you told the coach today on the Adjust screen. It is forgotten at midnight. */
data class Wish(val day: LocalDate, val minutes: Int? = null, val energy: Energy? = null)

/** Reads your history and asks the pure rules in `shared/coach` what to do today. It decides nothing itself. */
class CoachBrain(
    private val db: AgniDatabase,
    private val settings: SettingsStore,
    private val today: Today,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val clock: () -> LocalTime = LocalTime::now,
    private val pain: PainLog = PainLog(db, today),
    /** The form guide, which says what a painful area must avoid. Null = not known, and pain then means rest. */
    private val guide: () -> Guide? = { null },
    /** Last night's sleep from Health Connect, for a day without sleep in the journal. */
    private val sleep: suspend (LocalDate) -> Double? = { null },
) {
    private val wish = MutableStateFlow<Wish?>(null)
    private val reread = MutableStateFlow(0)

    /** What the plan is made of besides the day's history. */
    private data class Choices(val s: Settings, val planStart: Long, val coach: CoachSettings, val pain: List<PainReport>)

    private val choices: Flow<Choices> =
        combine(settings.settings, settings.planStartDay, settings.coach, pain.active, ::Choices)

    @OptIn(ExperimentalCoroutinesApi::class)
    val plan: Flow<TodayPlan> = today.date.flatMapLatest { date ->
        combine(history(date), db.journal().forDay(date.toEpochDay()), choices, wish, reread) { sessions, journal, c, w, _ ->
            build(date, sessions, journal, c, w?.takeIf { it.day == date })
        }
    }.distinctUntilChanged()

    /** Reads the date and Health Connect again: call when the app comes to the screen. */
    fun refresh() {
        today.now()
        reread.value++
    }

    /** The Adjust screen: remember the choice, so that Today, the alert and the watch show the same workout. */
    fun adjust(minutes: Int?, energy: Energy?) {
        wish.value = Wish(today.now(), minutes, energy)
    }

    /** What Adjust would give, without choosing it. */
    suspend fun preview(minutes: Int?, energy: Energy?): Advice {
        val date = today.now()
        return build(
            date, history(date).first(), db.journal().forDay(date.toEpochDay()).first(), choices.first(),
            Wish(date, minutes, energy),
        ).advice
    }

    /** The workout to start for a plan value: today's advice if it is the same one, else that workout for this week. */
    suspend fun workoutFor(planValue: String): Workout? {
        val now = plan.first()
        if (now.advice.workout != null && now.advice.planValue == planValue) return now.advice.workout
        val grown = Plan.fromValue(planValue)?.let { Progression.apply(it, now.week).workout } ?: return null
        val limits = painLimits(now.date, pain.active.first()) ?: return grown
        return PainRules.fit(grown, limits)
    }

    /** Null when nothing hurts, or when the guide does not know one of the areas. */
    private fun painLimits(date: LocalDate, reports: List<PainReport>): PainLimits? {
        if (reports.isEmpty()) return null
        val advice = guide()?.pain?.associateBy { it.area } ?: return null
        val areas = reports.map { advice[it.area] ?: return null }
        return PainLimits(
            avoid = areas.flatMapTo(mutableSetOf()) { it.avoid },
            instead = areas.flatMap { it.instead }.distinct(),
            old = reports.filter { date.toEpochDay() - it.day >= PainRules.DOCTOR_DAYS }.mapTo(mutableSetOf()) { it.area },
        )
    }

    /** The history covers eight weeks; after a longer break the comeback rule still has to know. */
    private suspend fun lastStrengthBefore(date: LocalDate): LocalDate? =
        pastSessions(db.workouts().sessionsOnce(0, date.toEpochDay() - 1), emptyList())
            .filter { it.kind == SessionKind.STRENGTH }.maxOfOrNull { it.day }

    private fun history(date: LocalDate): Flow<List<PastSession>> {
        val from = date.toEpochDay() - UsualTime.WEEKS * 7
        val to = date.toEpochDay()
        return combine(db.workouts().sessions(from, to), db.workouts().sets(from, to), ::pastSessions)
    }

    private suspend fun build(
        date: LocalDate,
        sessions: List<PastSession>,
        journal: JournalEntry?,
        choices: Choices,
        wish: Wish?,
    ): TodayPlan {
        val zone = zone()
        val overrides = choices.s.planOverrides
        val week = Progression.week(LocalDate.ofEpochDay(choices.planStart), date)
        val usual = usualTime(date, sessions, zone, choices.coach)
        val planned = Plan.forDate(date, overrides)
        val advice = DayAdvice.advise(
            AdviceInput(
                date = date,
                planned = planned,
                sessions = sessions,
                zone = zone,
                // Muscles rest until you train: later today at your usual time, or now if that has passed.
                at = maxOf(usual.time, clock()),
                // What you wrote wins over the watch.
                sleepHours = journal?.sleepHours ?: sleep(date),
                painAreas = choices.pain.mapTo(mutableSetOf()) { it.area },
                painLimits = painLimits(date, choices.pain),
                energy = wish?.energy ?: journal?.let(::energyOf),
                minutesAvailable = wish?.minutes,
                planWeek = week,
                planFor = { Plan.forDate(it, overrides) },
                lastStrength = lastStrengthBefore(date),
            )
        )
        return TodayPlan(date, planned, advice, usual, doneToday = sessions.any { it.day == date && it.completed }, week = week)
    }

    /** Journal energy is 1..5, 0 = not set. High energy alone never makes a workout harder: you choose that. */
    private fun energyOf(j: JournalEntry): Energy? = when (j.energy) {
        1, 2 -> Energy.TIRED
        3, 4, 5 -> Energy.OKAY
        else -> null
    }
}

/** Your usual start time on [date]: learned from your workouts, or your own time when you chose that. */
fun usualTime(date: LocalDate, sessions: List<PastSession>, zone: ZoneId, coach: CoachSettings): UsualTime =
    UsualTime.learn(date, if (coach.useMyTime) emptyList() else sessions, zone, coach.myTime)

/** Database rows in the form that the coach rules read. */
fun pastSessions(sessions: List<WorkoutSession>, sets: List<SetLog>): List<PastSession> {
    val bySession = sets.groupBy { it.sessionId }
    return sessions.map { s ->
        PastSession(
            day = LocalDate.ofEpochDay(s.day),
            workoutId = s.workoutId,
            kind = kindOf(s),
            startedAt = Instant.ofEpochMilli(s.startedAt),
            endedAt = Instant.ofEpochMilli(s.endedAt),
            sets = bySession[s.id].orEmpty().map { SetDone(it.exerciseId, it.setIndex, it.reps, it.weightKg, it.seconds, it.rir) },
            completed = s.completed,
            imported = s.imported,
        )
    }
}

private fun kindOf(s: WorkoutSession): SessionKind = when {
    !s.imported -> SessionKind.of(s.workoutId)
    s.exerciseType in ActivityImporter.strengthTypes -> SessionKind.STRENGTH
    else -> SessionKind.CARDIO
}

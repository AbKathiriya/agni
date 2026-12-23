package com.akash.agni.domain

import com.akash.agni.coach.Advice
import com.akash.agni.coach.AdviceInput
import com.akash.agni.coach.DayAdvice
import com.akash.agni.coach.Energy
import com.akash.agni.coach.PastSession
import com.akash.agni.coach.Progression
import com.akash.agni.coach.SessionKind
import com.akash.agni.coach.SetDone
import com.akash.agni.coach.UsualTime
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.DayKind
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.Plan
import com.akash.agni.data.SetLog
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
) {
    private val wish = MutableStateFlow<Wish?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val plan: Flow<TodayPlan> = today.date.flatMapLatest { date ->
        combine(history(date), db.journal().forDay(date.toEpochDay()), settings.settings, settings.planStartDay, wish) {
                sessions, journal, s, start, w ->
            build(date, sessions, journal, s.planOverrides, start, w?.takeIf { it.day == date })
        }
    }.distinctUntilChanged()

    /** The Adjust screen: remember the choice, so that Today, the alert and the watch show the same workout. */
    fun adjust(minutes: Int?, energy: Energy?) {
        wish.value = Wish(today.now(), minutes, energy)
    }

    /** What Adjust would give, without choosing it. */
    suspend fun preview(minutes: Int?, energy: Energy?): Advice {
        val date = today.now()
        return build(
            date, history(date).first(), db.journal().forDay(date.toEpochDay()).first(),
            settings.settings.first().planOverrides, settings.planStartDay.first(), Wish(date, minutes, energy),
        ).advice
    }

    /** The workout to start for a plan value: today's advice if it is the same one, else that workout for this week. */
    suspend fun workoutFor(planValue: String): Workout? {
        val now = plan.first()
        if (now.advice.workout != null && now.advice.planValue == planValue) return now.advice.workout
        return Plan.fromValue(planValue)?.let { Progression.apply(it, now.week).workout }
    }

    private fun history(date: LocalDate): Flow<List<PastSession>> {
        val from = date.toEpochDay() - UsualTime.WEEKS * 7
        val to = date.toEpochDay()
        return combine(db.workouts().sessions(from, to), db.workouts().sets(from, to), ::pastSessions)
    }

    private fun build(
        date: LocalDate,
        sessions: List<PastSession>,
        journal: JournalEntry?,
        overrides: Map<Long, String>,
        planStart: Long,
        wish: Wish?,
    ): TodayPlan {
        val zone = zone()
        val week = Progression.week(LocalDate.ofEpochDay(planStart), date)
        val usual = UsualTime.learn(date, sessions, zone)
        val planned = Plan.forDate(date, overrides)
        val advice = DayAdvice.advise(
            AdviceInput(
                date = date,
                planned = planned,
                sessions = sessions,
                zone = zone,
                // Muscles rest until you train: later today at your usual time, or now if that has passed.
                at = maxOf(usual.time, clock()),
                sleepHours = journal?.sleepHours,
                energy = wish?.energy ?: journal?.let(::energyOf),
                minutesAvailable = wish?.minutes,
                planWeek = week,
                planFor = { Plan.forDate(it, overrides) },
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
        )
    }
}

private fun kindOf(s: WorkoutSession): SessionKind = when {
    !s.imported -> SessionKind.of(s.workoutId)
    s.exerciseType in ActivityImporter.strengthTypes -> SessionKind.STRENGTH
    else -> SessionKind.CARDIO
}

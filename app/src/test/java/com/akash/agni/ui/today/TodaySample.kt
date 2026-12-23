package com.akash.agni.ui.today

import com.akash.agni.coach.Advice
import com.akash.agni.coach.AdviceKind
import com.akash.agni.coach.UsualTime
import com.akash.agni.data.Plan
import com.akash.agni.data.Settings
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import com.akash.agni.domain.Levels
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Tip
import com.akash.agni.domain.TipKind
import com.akash.agni.domain.TodayPlan
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Data for the Today tests. 2026-10-05 is a Monday. */
internal object TodaySample {
    val monday: LocalDate = LocalDate.of(2026, 10, 5)

    private fun usual() = UsualTime(LocalTime.of(18, 30), UsualTime.Source.CHOSEN, 0, UsualTime.Confidence.LOW, "")

    fun plan(
        date: LocalDate = monday,
        workout: Workout? = Plan.lowerCore.copy(minutes = 45),
        kind: AdviceKind = AdviceKind.PLANNED,
        headline: String = "Legs are ready.",
        reason: String = "Legs last worked on Friday. You slept 7 hours.",
        planned: Workout? = Plan.forDay(date.dayOfWeek),
    ) = TodayPlan(
        date, planned, Advice(workout, Plan.valueOf(workout), kind, headline, reason), usual(),
        doneToday = false, week = 3,
    )

    fun snapshot(date: LocalDate = monday, eaten: Double = 1130.0, settings: Settings = settings(date)) = Snapshot(
        settings = settings, today = date, currentWeight = 77.6, target = 1540, maintenance = 2040,
        todayLogs = emptyList(), eaten = eaten, protein = 68.0, carbs = 140.0, fat = 38.0,
        bank = 260, todaysWorkout = Plan.forDay(date.dayOfWeek), workoutDoneToday = false, sessionsThisWeek = 0,
        streak = 12, freezes = 2, history = emptyList(), level = Levels.of(420), measurements = emptyList(),
        rewards = emptyList(), workoutsDone = 14,
    )

    fun settings(date: LocalDate = monday) = Settings(startDay = date.minusDays(40).toEpochDay(), startWeightKg = 80.0)

    /** A finished workout of [workout] on [day] that started at [hour]:[minute] UTC. */
    fun done(day: LocalDate, workout: Workout, hour: Int = 6, minute: Int = 40, length: Int = 44): WorkoutSession {
        val start = day.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
        return WorkoutSession(
            day = day.toEpochDay(), workoutId = workout.id, title = workout.title,
            startedAt = start, endedAt = start + length * 60_000L,
        )
    }

    /** The six days before [date] as planned, all done. */
    fun week(date: LocalDate = monday) = (1L..6L).map { date.minusDays(it) }.mapNotNull { d ->
        Plan.forDay(d.dayOfWeek)?.let { done(d, it) }
    }

    fun data(plan: TodayPlan = plan(), sessions: List<WorkoutSession> = week(plan.date)) = TodayData(
        plan = plan, snap = snapshot(plan.date), sessions = sessions, zone = ZoneOffset.UTC,
    )

    val tip = Tip("protein_low", TipKind.FOOD, 20, "Protein is 24 g a day short", "Dahi or two eggs close most of the gap.")
}

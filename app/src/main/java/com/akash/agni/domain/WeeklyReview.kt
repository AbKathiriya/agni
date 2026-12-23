package com.akash.agni.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** One day of the reviewed week, from the app's start day on. */
data class ReviewDay(
    val date: LocalDate,
    val kcal: Double,
    val protein: Double,
    /** How many different meals have food. */
    val meals: Int,
    val target: Int,
    /** A workout was planned (a walk counts). */
    val planned: Boolean,
    val strengthPlanned: Boolean,
    /** A workout was finished, or the step goal covered a walk day. */
    val done: Boolean,
    /** Finished strength sessions. */
    val strengthDone: Int,
    /** Null when the steps are not known. */
    val steps: Long? = null,
)

/** One logged set with a weight. */
data class LiftSet(val exerciseId: String, val day: Long, val setIndex: Int, val reps: Int, val weightKg: Double) {
    /** Warm-up and body weight sets say nothing about strength. */
    val counts get() = setIndex > 0 && reps > 0 && weightKg > 0

    /** Epley's estimate of the one rep maximum: only used to rank sets against each other. */
    val strength get() = weightKg * (1 + reps / 30.0)
}

enum class ReviewAction(val title: String, val detail: String) {
    SLOW_DOWN("Eat a little more", "Add 150 to 200 kcal a day, mostly protein. It helps you keep muscle."),
    LOG_FOOD("Log food on more days", "Aim for 5 days with at least two meals logged. The advice gets better with it."),
    STRENGTH("Do your strength sessions", "Pick the days now. A 20 minute version counts."),
    PROTEIN("Add protein to one meal a day", "Dahi, dal, paneer, sprouts or two eggs."),
    STEPS("Walk 10 minutes after lunch and dinner", "That adds about 2,000 steps a day."),
    PLATEAU("Add about 2,000 steps a day", "Your target is already near the lowest safe amount, so keep eating the same."),
    KEEP_GOING("Keep going", "Do the same next week."),
}

data class Review(
    val from: LocalDate,
    val to: LocalDate,
    /** Average of the complete days, or null when there are none. */
    val avgKcal: Int?,
    val avgTarget: Int,
    val completeDays: Int,
    val days: Int,
    val proteinDays: Int,
    val workoutsDone: Int,
    val workoutsPlanned: Int,
    val strengthDone: Int,
    val strengthPlanned: Int,
    val action: ReviewAction,
)

/** The review of the last finished week (Monday to Sunday). No Android code here. */
object WeeklyReview {
    /** Full days needed before the week says enough about food. */
    const val MIN_FULL_DAYS = 4
    /** The same line as the coach's "you are eating too little" tip. */
    const val UNDER_KCAL = 400
    const val MIN_UNDER_DAYS = 3
    const val MIN_STEP_DAYS = 3

    fun monday(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun lastWeek(today: LocalDate): ClosedRange<LocalDate> = monday(today).minusDays(7)..monday(today).minusDays(1)

    /** The sheet opens by itself once, on a Monday. [seen] is the Monday it was last shown. */
    fun opensByItself(today: LocalDate, seen: LocalDate?) = today.dayOfWeek == DayOfWeek.MONDAY && seen != today

    /** Null when the week has no days yet, or nothing at all was logged in it. */
    fun of(
        days: List<ReviewDay>,
        proteinTarget: Int,
        stepGoal: Int,
        floorKcal: Int,
        trend: WeightTrend?,
    ): Review? {
        if (days.isEmpty() || days.none { it.meals > 0 || it.done || it.strengthDone > 0 }) return null
        val full = days.filter { DayRules.isComplete(it.meals, it.kcal) }
        val avgTarget = days.map { it.target }.average().toInt()
        val avgKcal = if (full.isEmpty()) null else full.map { it.kcal }.average().toInt()
        val proteinDays = days.count { it.meals > 0 && it.protein >= proteinTarget }
        val strengthDone = days.sumOf { it.strengthDone }
        val strengthPlanned = days.count { it.strengthPlanned }

        // A day with two meals but few calories is not "complete", yet it is exactly what eating too little looks like.
        val eaten = days.filter { it.meals >= DayRules.MIN_MEALS }
        val tooLittle = eaten.size >= MIN_UNDER_DAYS &&
            eaten.map { it.kcal }.average() < eaten.map { it.target }.average() - UNDER_KCAL
        val steps = days.mapNotNull { it.steps }.filter { it > 0 }

        val action = when {
            trend?.tooFast == true || tooLittle -> ReviewAction.SLOW_DOWN
            full.size < minOf(MIN_FULL_DAYS, days.size) -> ReviewAction.LOG_FOOD
            strengthDone < strengthPlanned -> ReviewAction.STRENGTH
            proteinDays * 2 < full.size -> ReviewAction.PROTEIN
            steps.size >= MIN_STEP_DAYS && steps.average() < stepGoal * 0.8 -> ReviewAction.STEPS
            trend?.plateau == true && avgTarget <= floorKcal + 100 -> ReviewAction.PLATEAU
            else -> ReviewAction.KEEP_GOING
        }
        return Review(
            from = days.first().date, to = days.last().date,
            avgKcal = avgKcal, avgTarget = avgTarget, completeDays = full.size, days = days.size,
            proteinDays = proteinDays,
            workoutsDone = days.count { it.done }, workoutsPlanned = days.count { it.planned },
            strengthDone = strengthDone, strengthPlanned = strengthPlanned,
            action = action,
        )
    }

    /**
     * The lift of the week: the one that grew most over its best before the week, else the strongest set.
     * Null when no set with a weight was logged in [from]..[to].
     */
    fun bestLift(sets: List<LiftSet>, from: Long, to: Long): LiftSet? {
        val counted = sets.filter { it.counts }
        val week = counted.filter { it.day in from..to }.groupBy { it.exerciseId }
            .mapValues { (_, l) -> l.maxBy { it.strength } }
        if (week.isEmpty()) return null
        val before = counted.filter { it.day < from }.groupBy { it.exerciseId }
            .mapValues { (_, l) -> l.maxOf { it.strength } }
        val grown = week.values.mapNotNull { s -> before[s.exerciseId]?.let { s to s.strength / it } }
            .filter { it.second > 1.0 }
        return grown.maxByOrNull { it.second }?.first ?: week.values.maxBy { it.strength }
    }
}

package com.akash.agni.domain

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

data class DayStatus(val day: LocalDate, val onTrack: Boolean, val usedFreeze: Boolean)

/**
 * The streak reached a multiple of 7 on [day]. The run of days it belongs to goes from [runStart];
 * the streak stayed at this number up to [end], so one bonus belongs to that whole stretch.
 */
data class Milestone(val day: Long, val streak: Int, val runStart: Long, val end: Long)

/** What is known about one day, for the streak. */
data class DayFacts(
    val day: Long,
    val target: Int,
    val kcal: Double,
    /** How many different meals have food. */
    val meals: Int,
    /** Food or a finished workout: the user has started to use the app. */
    val anyLog: Boolean,
    /** The training part of the day is met, see [DayRules.trained]. */
    val trained: Boolean,
    /**
     * For a day before the rules changed (December 2026): how many foods were logged. Such a day is judged
     * by the rule of that time, two foods or more, so that an update never takes a streak away. Null = today's rules.
     */
    val oldRuleItems: Int? = null,
)

data class StreakResult(val streak: Int, val freezes: Int, val history: List<DayStatus>, val milestones: List<Milestone>)

/** The rules for calories, the weekly bank, the streak and the step goal. No Android code here. */
object DayRules {
    const val MIN_MEALS = 2
    const val MIN_KCAL = 1000.0
    const val MAX_BANKED_PER_DAY = 200

    /** The lowest daily target the app uses. */
    fun floorKcal(male: Boolean) = if (male) 1500 else 1200

    /** A fixed target never goes below the floor. 0 means automatic and stays 0. */
    fun fixedTarget(typed: Int, male: Boolean) = if (typed <= 0) 0 else maxOf(typed, floorKcal(male))

    /** A complete day has food in two or more meals and at least 1,000 kcal. */
    fun isComplete(meals: Int, kcal: Double) = meals >= MIN_MEALS && kcal >= MIN_KCAL

    /**
     * What a finished day does to the bank. Eating over the target always comes out in full. Eating
     * under it only counts on a complete day, and at most 200 kcal of it.
     */
    fun bankDelta(target: Int, meals: Int, kcal: Double): Int {
        val saved = target - kcal.roundToInt()
        return when {
            saved < 0 -> saved
            isComplete(meals, kcal) -> minOf(saved, MAX_BANKED_PER_DAY)
            else -> 0
        }
    }

    /**
     * A rest day needs nothing. A walk day needs a workout or the step goal. Every other day needs a
     * workout.
     */
    fun trained(restDay: Boolean, walkDay: Boolean, hasSession: Boolean, stepsMet: Boolean?) =
        restDay || hasSession || (walkDay && stepsMet == true)

    /**
     * The step result to keep for a day. Today follows the goal as it is now. On a finished day a met
     * goal stays met; "not met" can still change for two days, because watch steps can arrive late.
     */
    fun stepsMet(stored: Boolean?, steps: Long?, goal: Int, daysAgo: Long): Boolean? {
        if (steps == null || steps <= 0) return stored
        val met = steps >= goal
        return when {
            daysAgo <= 0 -> met
            stored == null -> met
            !stored && met && daysAgo <= 2 -> true
            else -> stored
        }
    }

    /** Walks [days] (oldest first, ending with [today]) and counts the streak and the freezes. */
    fun streak(days: List<DayFacts>, today: Long): StreakResult {
        var streak = 0
        var freezes = 1
        var runningBank = 0
        var runStart = 0L
        var started = false
        var open: Milestone? = null
        val history = mutableListOf<DayStatus>()
        val milestones = mutableListOf<Milestone>()

        fun closeMilestone(day: Long) {
            open?.let { milestones += it.copy(end = day) }
            open = null
        }

        for (d in days) {
            val date = LocalDate.ofEpochDay(d.day)
            if (date.dayOfWeek == DayOfWeek.MONDAY) runningBank = 0
            val withinCalories = d.kcal <= d.target * 1.1 || d.kcal <= d.target + runningBank
            val oldComplete = d.oldRuleItems?.let { it >= 2 }
            val onTrack = (oldComplete ?: isComplete(d.meals, d.kcal)) && withinCalories && d.trained
            runningBank += when (oldComplete) {
                null -> bankDelta(d.target, d.meals, d.kcal)
                true -> d.target - d.kcal.roundToInt()
                false -> 0
            }
            started = started || d.anyLog

            // Today isn't over, and days before the first log don't cost a freeze.
            if (!onTrack && (d.day == today || !started)) {
                history += DayStatus(date, onTrack = false, usedFreeze = false)
                continue
            }
            if (onTrack) {
                closeMilestone(d.day)
                if (streak == 0) runStart = d.day
                streak++
                if (streak % 7 == 0) {
                    freezes = (freezes + 1).coerceAtMost(3)
                    open = Milestone(d.day, streak, runStart, d.day)
                }
                history += DayStatus(date, onTrack = true, usedFreeze = false)
            } else if (freezes > 0) {
                freezes--
                history += DayStatus(date, onTrack = false, usedFreeze = true)
            } else {
                closeMilestone(d.day)
                streak = 0
                history += DayStatus(date, onTrack = false, usedFreeze = false)
            }
        }
        closeMilestone(today)
        return StreakResult(streak, freezes, history, milestones)
    }

    /** The day a screen shows: today, unless the user opened another day. */
    fun shownDay(opened: LocalDate?, today: LocalDate): LocalDate = opened ?: today

    /** The opened day after moving by [days]. Null is today, which follows the date. No future days. */
    fun openedAfterShift(opened: LocalDate?, today: LocalDate, days: Long): LocalDate? {
        val next = shownDay(opened, today).plusDays(days)
        return if (next.isBefore(today)) next else null
    }
}

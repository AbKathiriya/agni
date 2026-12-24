package com.akash.agni.coach

import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Extra XP for coming back. A small reward for returning worked best in a large study of gym members. */
object WelcomeBack {
    const val XP = 25
    const val DAYS_AWAY = 3
    const val EVERY_DAYS = 7

    data class Bonus(val xp: Int, val text: String)

    /**
     * Call when a workout on [date] is finished. [sessions] may include it. [lastBonus] is the day of your last
     * welcome back bonus. Returns null for your very first workout: there is nothing to come back from.
     */
    fun check(
        date: LocalDate,
        sessions: List<PastSession>,
        lastBonus: LocalDate?,
        planFor: (LocalDate) -> Workout? = { Plan.forDate(it, emptyMap()) },
    ): Bonus? {
        if (lastBonus != null && ChronoUnit.DAYS.between(lastBonus, date) < EVERY_DAYS) return null
        val before = sessions.filter { it.completed && it.day < date }
        val previous = before.maxOfOrNull { it.day } ?: return null
        val away = ChronoUnit.DAYS.between(previous, date) - 1
        val missed = generateSequence(previous) { it.plusDays(1) }.takeWhile { it < date }.any { d ->
            planFor(d)?.isStrength == true && before.none { it.day == d && it.kind == SessionKind.STRENGTH }
        }
        if (away < DAYS_AWAY && !missed) return null
        return Bonus(XP, "Good to have you back. +$XP XP for showing up.")
    }
}

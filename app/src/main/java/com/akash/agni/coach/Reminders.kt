package com.akash.agni.coach

import com.akash.agni.data.CoachSettings
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Alerts other than the gym's. They count toward the same two a day. */
enum class ReminderKind { MEAL, WEIGH }

/** [at] equals "now" when it is due. */
data class Reminder(val at: Instant, val kind: ReminderKind, val title: String, val text: String)

/** When to remind about dinner and the weekly weigh-in. Only today's: ask again each day. */
object Reminders {
    val DINNER_AT: LocalTime = LocalTime.of(20, 45)
    val WEIGH_AT: LocalTime = LocalTime.of(7, 30)
    private val DINNER_LATEST = LocalTime.of(21, 45)
    private val WEIGH_LATEST = LocalTime.of(11, 0)
    /** "He usually logs": two meals or more on this many of the last 7 days (judgement). */
    const val USUAL_DAYS = 4

    fun next(
        now: Instant,
        zone: ZoneId,
        coach: CoachSettings,
        /** How many different meals were logged on each day. */
        meals: Map<LocalDate, Int>,
        /** Days with a weigh-in. */
        weighDays: List<LocalDate>,
        /** Kinds already sent today. */
        sent: Set<ReminderKind>,
    ): List<Reminder> {
        val today = gymDay(now, zone)
        val local = LocalDateTime.ofInstant(now, zone)
        fun slot(target: LocalTime, latest: LocalTime): Instant? {
            val t = maxOf(local, today.atTime(target))
            if (t > today.atTime(latest) || AlertPlanner.isQuiet(t.toLocalTime(), AlertSettings(quietFrom = coach.quietFrom, quietTo = coach.quietTo))) return null
            return maxOf(t.atZone(zone).toInstant(), now)
        }

        val out = mutableListOf<Reminder>()
        val usuallyLogs = (1L..7L).count { (meals[today.minusDays(it)] ?: 0) >= 2 } >= USUAL_DAYS
        if (coach.mealReminder && ReminderKind.MEAL !in sent && usuallyLogs && (meals[today] ?: 0) < 2) {
            slot(DINNER_AT, DINNER_LATEST)?.let {
                out += Reminder(it, ReminderKind.MEAL, "Log your dinner", "A quick note now keeps your day complete.")
            }
        }
        val weighedLately = weighDays.any { it > today.minusDays(3) }
        if (coach.weighReminder && ReminderKind.WEIGH !in sent && !weighedLately && usualWeighDay(weighDays, today) == today.dayOfWeek) {
            // Not before the quiet hours end, when they end in the morning.
            val from = if (coach.quietTo > WEIGH_AT && coach.quietTo <= WEIGH_LATEST) coach.quietTo else WEIGH_AT
            slot(from, WEIGH_LATEST)?.let {
                out += Reminder(it, ReminderKind.WEIGH, "Weigh-in day", "Step on the scale before breakfast.")
            }
        }
        return out.sortedBy { it.at }
    }

    /** The weekday you weighed in on most in the last 8 weeks, the latest one if two are equal. */
    fun usualWeighDay(weighDays: List<LocalDate>, today: LocalDate): DayOfWeek? =
        weighDays.distinct().filter { it < today && it >= today.minusWeeks(8) }
            .groupBy { it.dayOfWeek }
            .maxWithOrNull(compareBy<Map.Entry<DayOfWeek, List<LocalDate>>>({ it.value.size }, { it.value.max().toEpochDay() }))
            ?.key
}

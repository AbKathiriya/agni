package com.akash.agni.coach

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/** When you usually start, learned from your own workouts of the last [WEEKS] weeks. */
data class UsualTime(
    val time: LocalTime,
    val source: Source,
    /** Days the time is based on (0 for a chosen time). */
    val samples: Int,
    val confidence: Confidence,
    /** "You usually start at 6:40 on Mondays." */
    val sentence: String,
) {
    enum class Source { WEEKDAY, SAME_DAY_TYPE, CHOSEN }
    enum class Confidence { LOW, MEDIUM, HIGH }

    companion object {
        const val WEEKS = 8
        const val MIN_WEEKDAY = 2
        const val MIN_DAY_TYPE = 4
        /** HIGH needs this many of the same weekday, mostly within [TIGHT_MINUTES] of the median (judgement). */
        const val HIGH_SAMPLES = 4
        const val TIGHT_MINUTES = 30
        val DEFAULT: LocalTime = LocalTime.of(18, 30)

        fun learn(
            day: LocalDate,
            sessions: List<PastSession>,
            zone: ZoneId,
            chosen: LocalTime = DEFAULT,
        ): UsualTime {
            // The first strength or cardio start of each day: a second walk in the evening is not your gym time.
            val starts: Map<LocalDate, Int> = sessions
                .filter { it.completed && it.kind != SessionKind.OTHER }
                // An imported walk says nothing about when you go to the gym.
                .filter { !it.imported || it.kind == SessionKind.STRENGTH }
                .groupBy { gymDay(it.startedAt, zone) }
                .filterKeys { it < day && it >= day.minusWeeks(WEEKS.toLong()) }
                .mapValues { (_, l) -> l.minOf { shifted(it.startedAt.atZone(zone).toLocalTime()) } }

            val sameWeekday = starts.filterKeys { it.dayOfWeek == day.dayOfWeek }.values.toList()
            if (sameWeekday.size >= MIN_WEEKDAY) {
                val mid = median(sameWeekday)
                val tight = median(sameWeekday.map { abs(it - mid) }) <= TIGHT_MINUTES
                val sure = if (sameWeekday.size >= HIGH_SAMPLES && tight) Confidence.HIGH else Confidence.MEDIUM
                val t = unshifted(mid)
                return UsualTime(t, Source.WEEKDAY, sameWeekday.size, sure,
                    "You usually start at ${t.fullLabel()} on ${day.dayOfWeek.label()}s.")
            }
            val sameType = starts.filterKeys { isWeekend(it.dayOfWeek) == isWeekend(day.dayOfWeek) }.values.toList()
            if (sameType.size >= MIN_DAY_TYPE) {
                val t = unshifted(median(sameType))
                val type = if (isWeekend(day.dayOfWeek)) "weekends" else "weekdays"
                return UsualTime(t, Source.SAME_DAY_TYPE, sameType.size, Confidence.MEDIUM,
                    "You usually start at ${t.fullLabel()} on $type.")
            }
            return UsualTime(chosen, Source.CHOSEN, 0, Confidence.LOW, "Your gym time is set to ${chosen.fullLabel()}.")
        }

        private fun isWeekend(d: DayOfWeek) = d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY

        /** Minutes since the gym day started, so that 23:50 and 00:10 are 20 minutes apart. */
        private fun shifted(t: LocalTime) = Math.floorMod(t.hour * 60 + t.minute - DAY_STARTS_HOUR * 60, 1440)

        private fun unshifted(m: Int): LocalTime {
            val x = Math.floorMod(m + DAY_STARTS_HOUR * 60, 1440)
            return LocalTime.of(x / 60, x % 60)
        }

        private fun median(values: List<Int>): Int {
            val s = values.sorted()
            return (s[(s.size - 1) / 2] + s[s.size / 2]) / 2
        }
    }
}

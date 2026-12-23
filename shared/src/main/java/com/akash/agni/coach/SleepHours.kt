package com.akash.agni.coach

import java.time.Duration
import java.time.Instant

/** Hours asleep from sleep records. The watch and the phone can both write the same night, so overlaps count once. */
object SleepHours {
    /** Null when there is nothing: unknown sleep must never read as 0 hours. */
    fun of(spans: List<Pair<Instant, Instant>>): Double? {
        var total = 0L
        var until = Instant.MIN
        for ((start, end) in spans.sortedBy { it.first }) {
            val from = maxOf(start, until)
            if (end > from) {
                total += Duration.between(from, end).seconds
                until = end
            }
        }
        return if (total > 0) total / 3600.0 else null
    }
}

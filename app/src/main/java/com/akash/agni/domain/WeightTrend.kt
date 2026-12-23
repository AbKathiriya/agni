package com.akash.agni.domain

import kotlin.math.abs

/**
 * Pace of weight change from two averages, the last 14 days against the 14 before. Single weigh-ins move
 * by a kilo with water and salt, and two of them say little about fat.
 */
data class WeightTrend(
    /** Kg lost per week; negative when weight went up. */
    val lossPerWeekKg: Double,
    /** The same as a percentage of body weight. */
    val lossPerWeekPct: Double,
) {
    val tooFast get() = lossPerWeekPct > 1.0
    val plateau get() = abs(lossPerWeekPct) < 0.2
    val steady get() = !tooFast && !plateau && lossPerWeekKg >= 0.25

    companion object {
        private const val WINDOW = 14L
        private const val MIN_PER_WINDOW = 2
        /** Three weeks, less two days so a weigh-in that moves by a day doesn't hide the trend. */
        private const val MIN_SPAN_DAYS = 19L

        /**
         * [weighIns] are (epoch day, kg) pairs in any order; several on one day count once. Null until
         * each half has [MIN_PER_WINDOW] days with a weigh-in and they span about three weeks.
         */
        fun of(weighIns: List<Pair<Long, Double>>, today: Long): WeightTrend? {
            val days = weighIns.filter { it.first in today - 2 * WINDOW + 1..today }
                .groupBy({ it.first }, { it.second })
                .mapValues { it.value.average() }
            val (recent, before) = days.entries.partition { it.key > today - WINDOW }
            if (recent.size < MIN_PER_WINDOW || before.size < MIN_PER_WINDOW) return null
            if (days.keys.max() - days.keys.min() < MIN_SPAN_DAYS) return null
            val previous = before.map { it.value }.average()
            val weeks = (recent.map { it.key }.average() - before.map { it.key }.average()) / 7
            val loss = (previous - recent.map { it.value }.average()) / weeks
            return WeightTrend(loss, loss / previous * 100)
        }
    }
}

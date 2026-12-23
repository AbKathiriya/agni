package com.akash.agni.domain

/**
 * When two recordings are the same workout. A walk that starts in the last minute of a strength session
 * touches it in time but is its own workout, so at least half of the shorter one has to overlap.
 */
object OverlapRule {

    fun overlapMs(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Long =
        (minOf(aEnd, bEnd) - maxOf(aStart, bStart)).coerceAtLeast(0)

    fun sameWorkout(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean {
        val shorter = minOf(aEnd - aStart, bEnd - bStart)
        // A recording with no length can only be the same one delivered again.
        if (shorter <= 0) return aStart == bStart
        return overlapMs(aStart, aEnd, bStart, bEnd) * 2 >= shorter
    }

    /** The item that is the same workout as [start]..[end]; with several, the one with the largest overlap. */
    fun <T> bestMatch(items: List<T>, start: Long, end: Long, startOf: (T) -> Long, endOf: (T) -> Long): T? =
        items.filter { sameWorkout(startOf(it), endOf(it), start, end) }
            .maxByOrNull { overlapMs(startOf(it), endOf(it), start, end) }

    /**
     * Calories of an Agni workout after another recording of it arrives. Agni's number is kept, and a
     * missing one is filled. It only goes up, never down, and only when the other recording covers
     * [FULL_COVER] of the workout: the phone's own number is a read of whatever the watch had synced by
     * the time you finished, which can be a small part of it.
     */
    fun mergedKcal(agni: Double?, other: Double?, agniStart: Long, agniEnd: Long, start: Long, end: Long): Double? {
        if (agni == null) return other
        if (other == null || other <= agni) return agni
        val covered = overlapMs(agniStart, agniEnd, start, end) >= (agniEnd - agniStart) * FULL_COVER
        return if (covered) other else agni
    }

    private const val FULL_COVER = 0.8
}

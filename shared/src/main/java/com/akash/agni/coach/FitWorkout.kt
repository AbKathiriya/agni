package com.akash.agni.coach

import com.akash.agni.data.Block
import com.akash.agni.data.DayKind
import com.akash.agni.data.Kind
import com.akash.agni.data.Muscle
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout

enum class Energy { TIRED, OKAY, STRONG }

/** Makes a workout fit the time and energy you have. Exercises keep their order and weights. */
object FitWorkout {
    const val SECONDS_PER_REP = 3.5
    const val SETUP_SECONDS = 60
    private const val SHORT_WARMUP = 180
    private const val MIN_FINISHER = 300

    /** Estimated length. Uses the top of each rep range, so that the estimate is on the long side. */
    fun seconds(w: Workout): Int = w.blocks.sumOf { seconds(it) }

    private fun seconds(b: Block): Int {
        if (b.kind == Kind.CARDIO) return b.seconds
        val sides = if (b.perSide) 2 else 1
        fun work(reps: Int) = if (b.kind == Kind.TIMED) b.seconds * sides else (reps * SECONDS_PER_REP * sides).toInt()
        val warmupSet = if (b.warmupSet) work(b.repsMin) + b.restSec else 0
        return SETUP_SECONDS + warmupSet + b.sets * work(maxOf(b.repsMin, b.repsMax)) + (b.sets - 1).coerceAtLeast(0) * b.restSec
    }

    /** The up to [n] moves that work the most large muscles, in workout order. Core-only moves never qualify. */
    fun bigMoves(w: Workout, n: Int = 3): List<Block> {
        val moves = w.blocks.filter { it.kind == Kind.REPS }
        val picked = moves.sortedByDescending { (it.exercise.works - Muscle.CORE).size }
            .take(n).map { it.exerciseId }.toSet()
        return moves.filter { it.exerciseId in picked }
    }

    /** Never longer than [minutes] (10 or more). The title says the day and the time: "Legs, 20 min". */
    fun fit(w: Workout, minutes: Int, energy: Energy = Energy.OKAY): Workout {
        require(minutes >= 10) { "minutes must be 10 or more" }
        val limit = minutes * 60
        val name = when {
            w.dayKind == DayKind.WALK || w.dayKind == DayKind.REST -> w.title
            else -> w.dayKind.label
        }
        fun done(blocks: List<Block>): Workout {
            val out = w.copy(blocks = blocks)
            val mins = (seconds(out) + 59) / 60
            // Your own activity keeps the name you gave it.
            return out.copy(title = if (w.id == Plan.activity.id) w.title else "$name, $mins min", minutes = mins)
        }
        if (w.cardioOnly) {
            var left = limit
            return done(w.blocks.mapNotNull { b ->
                val s = minOf(b.seconds, left).also { left -= it }
                if (s > 0) b.copy(seconds = s) else null
            })
        }

        val warmup = w.blocks.firstOrNull()?.takeIf { it.kind == Kind.CARDIO }
        var main = w.blocks.filter { it !== warmup && it.kind != Kind.CARDIO }
        var finisher = w.blocks.filter { it !== warmup && it.kind == Kind.CARDIO }
        var start = warmup

        if (minutes <= 20) {
            start = warmup?.copy(seconds = SHORT_WARMUP)
            main = bigMoves(w).map { it.copy(sets = minOf(it.sets, 2)) }
            finisher = emptyList()
        } else if (minutes <= 30) {
            main = main.map { it.copy(sets = minOf(it.sets, 2)) }
            finisher = finisher.map { it.halved() }
        }

        main = when (energy) {
            Energy.TIRED -> main.map { it.copy(sets = if (it.sets <= 1) it.sets else maxOf(2, it.sets - 1)) }
            Energy.STRONG -> {
                val first = main.filter { it.kind == Kind.REPS }.take(2).map { it.exerciseId }
                main.map { if (it.exerciseId in first) it.copy(sets = it.sets + 1) else it }
            }
            Energy.OKAY -> main
        }

        fun all() = listOfNotNull(start) + main + finisher
        fun over() = all().sumOf { seconds(it) } > limit
        // Give up the least important thing first.
        if (over()) finisher = finisher.map { it.halved() }
        var i = main.lastIndex
        while (over() && i >= 0) {
            if (main[i].sets > 2) main = main.toMutableList().also { it[i] = it[i].copy(sets = it[i].sets - 1) }
            else i--
        }
        if (over()) finisher = emptyList()
        if (over()) start = start?.let { it.copy(seconds = minOf(it.seconds, SHORT_WARMUP)) }
        while (over() && main.size > 1) main = main.dropLast(1)
        while (over() && main.any { it.sets > 1 }) main = main.map { it.copy(sets = maxOf(1, it.sets - 1)) }
        if (over()) main = emptyList()
        return done(all())
    }

    /** A shorter cardio finisher keeps its hard and easy rhythm; only the number of rounds drops. */
    private fun Block.halved() = copy(seconds = minOf(seconds, maxOf(MIN_FINISHER, seconds / 2)))
}

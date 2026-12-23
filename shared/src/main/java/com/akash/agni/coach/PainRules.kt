package com.akash.agni.coach

import com.akash.agni.data.Block
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Load
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout

/**
 * What the form guide says about the areas that hurt now: all their [avoid] lists together and their [instead]
 * moves. [old] are the areas that have hurt for a week or more.
 */
data class PainLimits(val avoid: Set<String>, val instead: List<String>, val old: Set<String> = emptySet())

/** Takes the moves that load a painful area out of a workout. An app is not a doctor: it only leaves things out. */
object PainRules {
    const val DOCTOR_DAYS = 7

    /** The guide lists no sport. Someone who must not walk must not play either. */
    private fun allowed(id: String, limits: PainLimits) =
        id !in limits.avoid && !(id == "free_activity" && "long_walk" in limits.avoid)

    /**
     * [w] without the moves to avoid. Each one is replaced by its first allowed swap, else by an allowed move of
     * [PainLimits.instead] that is not in the workout yet, else left out. Null when nothing useful is left.
     */
    fun fit(w: Workout, limits: PainLimits): Workout? {
        val used = w.blocks.mapTo(mutableSetOf()) { it.exerciseId }
        val blocks = w.blocks.mapNotNull { b ->
            val swaps = b.swaps.filter { allowed(it, limits) }
            if (allowed(b.exerciseId, limits)) return@mapNotNull b.copy(swaps = swaps)
            val swap = swaps.firstOrNull { it !in used }
            if (swap != null) {
                used += swap
                return@mapNotNull b.copy(exerciseId = swap, swaps = swaps - swap)
            }
            val cardio = b.kind == Kind.CARDIO
            val other = limits.instead
                .filter { allowed(it, limits) && it !in used && (Exercises.byId[it]?.load == Load.CARDIO) == cardio }
                // A move for the same muscles first.
                .minByOrNull { if (Exercises.byId.getValue(it).works.any { m -> m in b.exercise.works }) 0 else 1 }
                ?: return@mapNotNull null
            used += other
            if (cardio) b.copy(exerciseId = other, swaps = emptyList(), intervals = null) else replacement(other, b, limits)
        }
        // A warm-up alone is not a workout.
        val useful = if (w.isStrength) blocks.any { it.kind != Kind.CARDIO } else blocks.isNotEmpty()
        if (!useful) return null
        if (blocks == w.blocks) return w
        val out = w.copy(blocks = blocks)
        return if (w.cardioOnly) out else out.copy(minutes = (FitWorkout.seconds(out) + 59) / 60)
    }

    /** [id] as the plan prescribes it, with no more sets than the move it replaces. */
    private fun replacement(id: String, old: Block, limits: PainLimits): Block {
        val planned = Plan.all.flatMap { it.blocks }.firstOrNull { it.exerciseId == id }
            ?: Block(id, sets = 2, repsMin = 8, perSide = true, restSec = 45)
        return planned.copy(sets = minOf(planned.sets, old.sets), swaps = planned.swaps.filter { allowed(it, limits) }, warmupSet = false)
    }

    /** "Your knee hurts." / "Your knee and lower back hurt." */
    fun hurts(areas: Set<String>): String {
        val names = areas.sorted().map { it.replace('_', ' ') }
        val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + " and " + names.last()
        return "Your $list ${if (names.size == 1) "hurts" else "hurt"}."
    }

    /** For pain of a week or more. */
    fun doctor(areas: Set<String>): String {
        val names = areas.sorted().joinToString(" and ") { it.replace('_', ' ') }
        return "Your $names ${if (areas.size == 1) "has" else "have"} hurt for a week or more. See a doctor."
    }
}

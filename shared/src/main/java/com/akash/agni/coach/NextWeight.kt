package com.akash.agni.coach

import com.akash.agni.data.Block
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Load
import com.akash.agni.data.Muscle
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.roundToInt

/** How the day changes the weight: no step up on a lighter day, one real step down after a long break. */
enum class Ease { NORMAL, HOLD, STEP_DOWN }

/**
 * What to lift next: reps first, weight only when the next step is small enough, never more than one step.
 * For dumbbells the rep goal depends on the weight, because 5 lb on top of 20 lb is a 25% jump.
 */
object NextWeight {
    /** The heaviest dumbbell in your gym. */
    const val MAX_DUMBBELL_LB = 50.0

    /** The sets of one exercise on one day, in the order done. */
    data class Day(val date: LocalDate, val sets: List<SetDone>)

    enum class Step { FIRST, SAME, UP, DOWN }

    data class Next(
        /** 0 = no weight to fill in (body weight, or the first time). */
        val weightKg: Double,
        /** Your reps last time, set by set, to fill in; one value (the bottom of the range) after a weight change. */
        val reps: List<Int>,
        /** Reps on every set before the weight goes up. */
        val goalReps: Int,
        val step: Step,
        val reason: String,
        /** A harder exercise to move to, when this one has no heavier or longer version left. */
        val swapTo: String? = null,
        /** True while you only have to collect reps; [upKg] then is the weight after the goal, 0 for none. */
        val building: Boolean = false,
        val upKg: Double = 0.0,
        /** An easier day or week: no more reps than last time. */
        val easy: Boolean = false,
    ) {
        /** [setNumber] starts at 1. */
        fun repsFor(setNumber: Int): Int = reps.getOrElse(setNumber - 1) { reps.last() }
    }

    fun history(sessions: List<PastSession>, exerciseId: String): List<Day> = sessions
        .flatMap { s -> s.sets.filter { it.exerciseId == exerciseId }.map { s.day to it } }
        .groupBy({ it.first }, { it.second })
        .map { (d, sets) -> Day(d, sets) }
        .sortedBy { it.date }

    /** Reps on every set that earn the next dumbbell. */
    fun dumbbellGoal(weightKg: Double): Int {
        val lb = (WeightUnit.LB.fromKg(weightKg) * 2).roundToInt() / 2.0
        return when {
            lb <= 20 -> 20
            lb < 35 -> 15
            else -> 12
        }
    }

    /** Reps on every set of [block] that earn more weight. */
    private fun goalReps(block: Block, weightKg: Double, repShift: Int): Int {
        val top = if (block.repsMax > 0) block.repsMax else block.repsMin
        // In a split squat you also lift yourself, so 5 lb more is a small step: the block's own range is enough.
        val liftsYourself = block.perSide && Muscle.QUADS in block.exercise.works
        if (block.exercise.load != Load.DUMBBELL || weightKg <= 0 || liftsYourself) return top
        return maxOf(dumbbellGoal(weightKg) + repShift, block.repsMin)
    }

    /**
     * For the next session. [block] is today's block; [repShift] comes from [Progression.repShift];
     * [hold] keeps the weight (easier week), and [ease] follows the coach's advice for the day.
     */
    fun next(
        history: List<Day>, block: Block, unit: WeightUnit, repShift: Int = 0, hold: Boolean = false, ease: Ease = Ease.NORMAL,
    ): Next {
        val next = rule(history, block, unit, repShift, hold, ease)
        if (!hold && ease == Ease.NORMAL || next.step == Step.FIRST) return next
        // Exercises without a weight have no rule of their own for an easier day.
        return if (next.building || next.swapTo != null || next.weightKg <= 0.0)
            next.copy(reason = "Lighter day. The same reps as last time.", swapTo = null, building = false, easy = true)
        else next.copy(easy = true)
    }

    private fun rule(history: List<Day>, block: Block, unit: WeightUnit, repShift: Int, hold: Boolean, ease: Ease): Next {
        val load = block.exercise.load
        if (block.kind != Kind.REPS) return Next(0.0, listOf(0), 0, Step.SAME, "Same as last time.")
        val days = history.sortedBy { it.date }.map { d -> d.sets.filter { it.isReal && it.reps > 0 } }.filter { it.isNotEmpty() }
        val last = days.lastOrNull()
        val weighted = load == Load.DUMBBELL || load == Load.MACHINE || load == Load.CABLE
        val top = if (block.repsMax > 0) block.repsMax else block.repsMin

        if (last == null) return Next(
            0.0, listOf(block.repsMin), top, Step.FIRST,
            if (weighted) "First time. Pick a weight that you could lift 2 or 3 more times."
            else "First time. Stop while you can still do 2 more with good form.",
        )

        val weight = if (weighted) last.last().weightKg.coerceAtLeast(0.0) else 0.0
        if (weight <= 0.0) return repsOnly(last, block, top, unit)

        val dumbbell = load == Load.DUMBBELL
        val goal = goalReps(block, weight, repShift)
        val step = unit.step
        val max = if (dumbbell) floor(unit.fromKg(WeightUnit.LB.toKg(MAX_DUMBBELL_LB)) / step) * step else Double.MAX_VALUE
        val now = (unit.fromKg(weight) * 2).roundToInt() / 2.0
        fun show(v: Double) = "${v.oneDp()} ${unit.label}"
        fun atWeight(sets: List<SetDone>) = sets.filter { it.weightKg == sets.last().weightKg }
        fun kg(v: Double) = unit.toKg(minOf(v, max))

        val sets = atWeight(last)
        val did = sets.joinToString(", ") { it.reps.toString() }
        val lastReps = sets.map { it.reps }

        // Too heavy: nothing left and short of the range on the first set, or short of it two sessions running.
        val first = sets.first()
        val before = days.getOrNull(days.lastIndex - 1)?.let(::atWeight)
        val emptyTank = first.rir == 0 && first.reps < block.repsMin
        val twice = before != null && before.last().weightKg == last.last().weightKg &&
            sets.any { it.reps < block.repsMin } && before.any { it.reps < block.repsMin }
        val lower = now - step
        if (ease == Ease.STEP_DOWN) return if (lower >= step - 0.01) Next(
            kg(lower), listOf(block.repsMin), goal, Step.DOWN,
            "Easing back in. Use ${show(minOf(lower, max))}, one step lighter than last time.",
        ) else Next(kg(now), listOf(block.repsMin), goal, Step.SAME, "Easing back in. Stay at ${show(minOf(now, max))}.")
        if ((emptyTank || twice) && lower >= step - 0.01) return Next(
            kg(lower), listOf(block.repsMin), goal, Step.DOWN,
            "You did $did. Go down to ${show(minOf(lower, max))} and get at least ${block.repsMin}.",
        )

        val reached = sets.size >= block.sets && sets.all { it.reps >= goal && (dumbbell || it.rir != 0) }
        val up = now + step
        return when {
            hold -> Next(kg(now), lastReps, goal, Step.SAME, "Easier week. Stay at ${show(minOf(now, max))}.")
            ease == Ease.HOLD -> Next(kg(now), lastReps, goal, Step.SAME, "Lighter day. Stay at ${show(minOf(now, max))}.")
            reached && up > max + 0.01 -> heaviest(block, max, lastReps, goal, unit)
            reached -> Next(
                kg(up), listOf(block.repsMin), goal, Step.UP,
                "You did $did. Go up to ${show(up)} and start at ${block.repsMin}.",
            )
            up > max + 0.01 -> Next(kg(now), lastReps, goal, Step.SAME, "You did $did. Aim for $goal on every set.", building = true)
            sets.all { it.reps >= goal } && sets.size >= block.sets -> Next(
                kg(now), lastReps, goal, Step.SAME, "You did $did. Go up when you have 1 rep left in the tank.",
            )
            else -> Next(
                kg(now), lastReps, goal, Step.SAME,
                "You did $did. Aim for $goal before you go up to ${show(up)}.", building = true, upKg = kg(up),
            )
        }
    }

    /**
     * After a set in the running session: go down at once if the first set was far too heavy, else keep the weight.
     * Weight never goes up in the middle of a session.
     */
    fun afterSet(done: SetDone, block: Block, unit: WeightUnit): Next {
        val top = if (block.repsMax > 0) block.repsMax else block.repsMin
        val goal = goalReps(block, done.weightKg, 0)
        val lower = (unit.fromKg(done.weightKg) * 2).roundToInt() / 2.0 - unit.step
        if (done.setIndex == 1 && done.rir == 0 && done.reps < block.repsMin && lower >= unit.step - 0.01) return Next(
            unit.toKg(lower), listOf(block.repsMin), goal, Step.DOWN,
            "That was too heavy. Try ${lower.oneDp()} ${unit.label}.",
        )
        return Next(done.weightKg, listOf(done.reps), goal, Step.SAME, "Same weight. Aim for $goal.")
    }

    private val harder = mapOf(
        "incline_pushup" to "knee_pushup", "knee_pushup" to "pushup",
        "trx_split_squat" to "split_squat", "band_pulldown" to "lat_pulldown",
    )

    private fun repsOnly(last: List<SetDone>, block: Block, top: Int, unit: WeightUnit): Next {
        val did = last.joinToString(", ") { it.reps.toString() }
        val reps = last.map { it.reps }
        // A dumbbell move done without a dumbbell: we never add one for you (it was 0 last time).
        if (block.exercise.load == Load.DUMBBELL) {
            val light = "${unit.step.oneDp()} ${unit.label}"
            return Next(0.0, reps, top, Step.SAME, "You did $did. Add reps. When it is easy, try $light.")
        }
        val reached = last.size >= block.sets && last.all { it.reps >= top }
        val next = harder[block.exerciseId]
        return when {
            reached && next != null -> Next(
                0.0, reps, top, Step.SAME,
                "You did $did. Try the harder one: ${Exercises.byId.getValue(next).name.lowercase()}.", next,
            )
            reached -> Next(0.0, reps, top, Step.SAME, "You did $did. Go slower to make it harder.")
            else -> Next(0.0, reps, top, Step.SAME, "You did $did. Aim for $top on every set.", building = true)
        }
    }

    private fun heaviest(block: Block, max: Double, reps: List<Int>, goal: Int, unit: WeightUnit): Next {
        val (swap, advice) = when (block.exerciseId) {
            "goblet_squat" -> "split_squat" to "Move to a heavier split squat, or the leg press."
            "db_rdl" -> null to "Do it on one leg at a time."
            "split_squat" -> "leg_press" to "Add the leg press."
            "db_bench" -> "machine_chest_press" to "Move to the chest press machine."
            "db_shoulder_press" -> "machine_shoulder_press" to "Move to the shoulder press machine."
            else -> null to "Lower it more slowly."
        }
        return Next(unit.toKg(max), reps, goal, Step.SAME, "${max.oneDp()} ${unit.label} is the heaviest dumbbell. $advice", swap)
    }
}

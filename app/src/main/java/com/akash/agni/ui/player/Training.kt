package com.akash.agni.ui.player

import com.akash.agni.data.ExerciseGuide
import com.akash.agni.data.Guide
import com.akash.agni.data.Kind
import com.akash.agni.data.Exercises
import com.akash.agni.data.PainAdvice
import com.akash.agni.data.Load
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import com.akash.agni.data.Block
import kotlin.math.floor
import kotlin.math.roundToInt

/** One set done before this workout, as far as the player needs it. */
data class Past(
    val exerciseId: String,
    val day: Long,
    val setIndex: Int,
    val reps: Int,
    val weightKg: Double,
    val seconds: Int,
)

/** How often you did an exercise, before the player stops showing how to do it first. */
const val LEARN_UNTIL = 3

fun timesDone(history: List<Past>, exerciseId: String): Int =
    history.filter { it.exerciseId == exerciseId }.map { it.day }.distinct().size

fun needsLearn(history: List<Past>, exerciseId: String): Boolean = timesDone(history, exerciseId) < LEARN_UNTIL

/** The exercise to suggest learning before [guide]'s one: only when you never did either of the two. */
fun learnFirstFor(guide: ExerciseGuide?, history: List<Past>): String? {
    val first = guide?.learnFirst ?: return null
    return first.takeIf { timesDone(history, guide.id) == 0 && timesDone(history, first) == 0 }
}

/** The real sets of the latest day this exercise was done. */
fun lastSets(history: List<Past>, exerciseId: String): List<Past> {
    val mine = history.filter { it.exerciseId == exerciseId && it.setIndex > 0 }
    val day = mine.maxOfOrNull { it.day } ?: return emptyList()
    return mine.filter { it.day == day }
}

/** "Last time you did 11." for set number [set], or null when there is nothing to say. */
fun lastTimeLine(history: List<Past>, exerciseId: String, set: Int, kind: Kind): String? {
    val sets = lastSets(history, exerciseId)
    val like = sets.firstOrNull { it.setIndex == set } ?: sets.lastOrNull() ?: return null
    return when {
        kind == Kind.REPS && like.reps > 0 -> "Last time you did ${like.reps}."
        kind == Kind.TIMED && like.seconds > 0 -> "Last time you held ${like.seconds} s."
        else -> null
    }
}

/**
 * A careful first weight in your unit: the guide's pounds, rounded down to a weight that exists, so that a
 * guess is never heavier than what the guide says.
 */
fun firstDayWeight(guide: ExerciseGuide?, unit: WeightUnit): String? {
    val w = guide?.startLb ?: return null
    fun snap(lb: Int): Double {
        val value = unit.fromKg(WeightUnit.LB.toKg(lb.toDouble()))
        return floor(value / unit.step + 1e-6).coerceAtLeast(1.0) * unit.step
    }
    val low = snap(w.minLb)
    val high = snap(w.maxLb)
    val range = if (high > low) "${low.oneDp()} to ${high.oneDp()}" else low.oneDp()
    return "First day: try $range ${unit.label}" + if (w.each) " in each hand." else "."
}

/** Whether [exerciseId] is lifted with a dumbbell in each hand. */
fun perHand(exerciseId: String): Boolean {
    val e = Exercises.byId[exerciseId] ?: return false
    return e.load == Load.DUMBBELL && e.equipment.startsWith("Dumbbells")
}

/** What to fetch or set before the next set. */
fun setUpHint(exerciseId: String, weightKg: Double, unit: WeightUnit, guide: ExerciseGuide?): String? {
    val load = Exercises.byId[exerciseId]?.load ?: return null
    val shown = (unit.fromKg(weightKg) * 2).roundToInt() / 2.0
    val w = "${shown.oneDp()} ${unit.label}"
    return when {
        shown > 0 && load == Load.DUMBBELL && perHand(exerciseId) -> "Take two $w dumbbells."
        shown > 0 && load == Load.DUMBBELL -> "Take one $w dumbbell."
        shown > 0 && (load == Load.MACHINE || load == Load.CABLE) -> "Set $w on the machine."
        else -> guide?.setup?.firstOrNull()
    }
}

/** Exercises that stay away from any area that hurts now. */
fun avoided(pain: List<PainAdvice>, areas: Set<String>): Set<String> =
    pain.filter { it.area in areas }.flatMap { it.avoid }.toSet()

private val holds = setOf("plank", "side_plank")

/**
 * The exercise to offer when [block]'s one hurts: one of the advice's "instead" list that fits the way this
 * block is counted, a listed swap of the block first. Null when there is none: then you skip it.
 */
fun safeExercise(advice: PainAdvice, block: Block, avoid: Set<String>): String? {
    val ok = advice.instead.filter { id ->
        val e = Exercises.byId[id]
        e != null && id != block.exerciseId && id !in avoid && id !in advice.avoid &&
            (e.load == Load.CARDIO) == (block.kind == Kind.CARDIO) && (id in holds) == (block.kind == Kind.TIMED)
    }
    return ok.firstOrNull { it in block.swaps } ?: ok.firstOrNull()
}

/** What the "Something hurts" panel shows. [safe] is the exercise it offers instead, if one fits. */
data class HurtUi(
    val emergency: String,
    val disclaimer: String,
    val areas: List<PainAdvice>,
    val chosen: PainAdvice?,
    val safe: String?,
)

fun hurtUi(guide: Guide, chosen: String?, safe: (PainAdvice) -> String?): HurtUi {
    val area = guide.pain.firstOrNull { it.area == chosen }
    return HurtUi(guide.emergency, guide.disclaimer, guide.pain, area, area?.let(safe))
}

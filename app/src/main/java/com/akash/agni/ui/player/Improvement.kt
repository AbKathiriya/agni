package com.akash.agni.ui.player

import com.akash.agni.data.Exercises
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import kotlin.math.roundToInt

/**
 * One line on what was better today than the time before: more weight first, then more reps at no less
 * weight, then more time. Null when nothing was better, so that the screen never invents praise.
 */
fun improvement(today: List<Past>, before: List<Past>, unit: WeightUnit): String? {
    val pairs = today.filter { it.setIndex > 0 }.groupBy { it.exerciseId }.mapNotNull { (id, now) ->
        val last = lastSets(before, id)
        if (last.isEmpty()) null else Triple(Exercises.byId[id]?.name ?: return@mapNotNull null, now, last)
    }
    fun shown(kg: Double) = (unit.fromKg(kg) * 2).roundToInt() / 2.0
    for ((name, now, last) in pairs) {
        val new = shown(now.maxOf { it.weightKg })
        val old = shown(last.maxOf { it.weightKg })
        if (old > 0 && new > old) return "$name: ${new.oneDp()} ${unit.label}, up from ${old.oneDp()} ${unit.label}."
    }
    for ((name, now, last) in pairs) {
        val reps = now.sumOf { it.reps }
        val old = last.sumOf { it.reps }
        if (old > 0 && reps > old && shown(now.maxOf { it.weightKg }) >= shown(last.maxOf { it.weightKg })) {
            return "$name: $reps reps, ${reps - old} more than last time."
        }
    }
    for ((name, now, last) in pairs) {
        if (now.any { it.reps > 0 }) continue
        val sec = now.sumOf { it.seconds }
        val old = last.sumOf { it.seconds }
        if (old > 0 && sec > old) {
            return if (old >= 120) "$name: ${sec / 60} min, up from ${old / 60} min.".takeIf { sec / 60 > old / 60 }
            else "$name: $sec seconds, ${sec - old} more than last time."
        }
    }
    return null
}

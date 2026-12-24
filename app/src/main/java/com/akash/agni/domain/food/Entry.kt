package com.akash.agni.domain.food

import java.time.LocalTime
import kotlin.math.abs

/** Ignores a second identical tap within [windowMillis], so a double tap never logs twice. */
class TapGuard(private val windowMillis: Long = 1_500, private val millis: () -> Long) {
    private val last = HashMap<String, Long>()

    /** True if this tap should act. */
    fun first(key: String): Boolean {
        if (recent(key)) return false
        last[key] = millis()
        return true
    }

    fun recent(key: String): Boolean = last[key]?.let { millis() - it < windowMillis } == true

    /** After an undo the same tap is wanted again. */
    fun reset() = last.clear()
}

/** The meal a log most likely belongs to when nothing says otherwise. */
fun mealAt(time: LocalTime): MealName = when {
    time.hour < 11 -> MealName.BREAKFAST
    time.hour < 16 -> MealName.LUNCH
    time.hour < 19 -> MealName.SNACKS
    else -> MealName.DINNER
}

/** 2.0 as "2", 1.5 as "1.5", 0.25 as "0.25". */
fun plainNumber(v: Double): String {
    val hundredths = Math.round(v * 100)
    return if (hundredths % 100 == 0L) (hundredths / 100).toString()
    else (hundredths / 100.0).toString()
}

private val PLURALS = mapOf(
    "piece" to "pieces", "katori" to "katoris", "cup" to "cups", "glass" to "glasses", "plate" to "plates",
    "slice" to "slices", "scoop" to "scoops", "serving" to "servings", "handful" to "handfuls",
)

/** [servings] of a food sold by [unit], in home units: "3 pieces", "1.5 katoris", "150 g", "9 pieces". */
fun amountText(servings: Double, unit: String): String {
    val parts = unit.trim().split(" ", limit = 2)
    val per = parts.first().toDoubleOrNull()?.takeIf { parts.size > 1 && it > 0 }
    val name = if (per == null) unit.trim() else parts[1]
    val count = servings * (per ?: 1.0)
    val word = if (count > 1.0) PLURALS[name] ?: name else name
    return "${plainNumber(count)} $word"
}

/** One step of the amount stepper: half a serving, never below half (or below a smaller amount he typed). */
fun stepServings(servings: Double, up: Boolean): Double {
    val next = if (up) servings + 0.5 else servings - 0.5
    // 0.2 + 0.5 lands on the next half, so the usual amounts stay reachable.
    val snapped = if (abs(next * 2 - Math.round(next * 2)) > 1e-9) {
        (if (up) Math.floor(next * 2) else Math.ceil(next * 2)) / 2
    } else next
    return if (up) snapped else maxOf(snapped, minOf(0.5, servings))
}

/** Foods whose name or aliases hold [query], the ones he logs most first. */
fun searchFoods(query: String, foods: List<FoodRef>, limit: Int = 30): List<FoodRef> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    return foods.filter { q in it.name.lowercase() || q in it.aliases.lowercase() }
        .sortedWith(
            compareByDescending<FoodRef> { it.useCount }
                .thenByDescending { it.name.lowercase().startsWith(q) }
                .thenBy { it.name.lowercase() },
        )
        .take(limit)
}

/**
 * What going [over] the target means. [bank] is what earlier days of this week saved; only today can lean
 * on it.
 */
fun overLine(over: Int, bank: Int?, isToday: Boolean): String = when {
    !isToday -> "$over over on this day."
    bank != null && bank >= over -> "$over over. The bank covers it."
    else -> "$over over. It comes out of this week's bank."
}

/** A typed amount. "1,000" is a thousand, "1,5" one and a half. */
fun amountValue(text: String): Double? {
    val t = text.trim()
    val plain = if (THOUSANDS.matches(t)) t.replace(",", "") else t.replace(',', '.')
    return plain.toDoubleOrNull()?.takeIf { it >= 0 && !it.isInfinite() }
}

private val THOUSANDS = Regex("""[1-9]\d{0,2}(,\d{3})+(\.\d+)?""")

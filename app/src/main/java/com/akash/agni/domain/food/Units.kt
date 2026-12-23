package com.akash.agni.domain.food

/** Spoken units and how they map onto a food's own unit ("katori", "50 g", "6 pieces"). */
internal object Units {
    val sizes = setOf("small", "big", "large", "medium", "nani", "moti", "full")

    val words: Map<String, String> = buildMap {
        fun add(unit: String, vararg spoken: String) = spoken.forEach { put(it, unit) }
        add("piece", "piece", "pieces", "pc", "pcs", "nang")
        add("katori", "katori", "katoris", "vatki", "vadki", "bowl", "bowls")
        add("cup", "cup", "cups", "mug", "mugs")
        add("glass", "glass", "glasses")
        add("plate", "plate", "plates", "dish")
        add("slice", "slice", "slices")
        add("tbsp", "tbsp", "tablespoon", "tablespoons")
        add("tsp", "tsp", "teaspoon", "teaspoons")
        add("spoon", "spoon", "spoons", "chamach", "chamchi")
        add("scoop", "scoop", "scoops")
        add("handful", "handful", "handfuls", "mutthi")
        add("serving", "serving", "servings")
        add("g", "g", "gm", "gms", "gram", "grams")
        add("ml", "ml")
    }

    /**
     * Servings for [value] of [spoken] units of a food sold as [foodUnit], and whether that was a real
     * conversion. When it wasn't, the number he said is kept and the caller must ask him to check.
     */
    fun servings(value: Double, spoken: String?, foodUnit: String): Pair<Double, Boolean> {
        val parts = foodUnit.trim().lowercase().split(" ")
        val per = parts.first().toDoubleOrNull()?.takeIf { parts.size > 1 && it > 0 } ?: 1.0
        val last = parts.last()
        val base = words[last] ?: last
        val counted = base == "piece" || base == "slice" || base == "tbsp" || base == "tsp"
        return when {
            // "2 beers" is two cans; "2 paneer" for a 100 g row is anyone's guess.
            spoken == null -> when {
                base == "piece" && per > 1 -> value / per to true
                base == "g" -> value to (value == 1.0)
                else -> value to true
            }
            spoken == base && (base == "g" || base == "ml") -> value / per to true
            spoken == base && counted -> value / per to true
            spoken == base -> value to true
            spoken == "piece" && (base == "piece" || base == "slice") -> value / per to true
            spoken == "tbsp" && base == "tsp" -> value * 3 / per to true
            spoken == "tsp" && base == "tbsp" -> value / 3 / per to true
            // A plate of pani puri or one scoop is simply one serving of it.
            spoken == "serving" || (spoken == "plate" && per > 1) -> value to true
            spoken == "spoon" && (base == "tbsp" || base == "tsp") -> value to true
            // 100 grams of a katori food is not 100 katoris.
            spoken == "g" || spoken == "ml" -> 1.0 to false
            else -> value to false
        }
    }
}

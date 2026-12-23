package com.akash.agni.domain.food

/** Energy and macros of some amount of food. */
data class Nutrition(val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0) {
    operator fun plus(o: Nutrition) = Nutrition(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat)
    operator fun times(k: Double) = Nutrition(kcal * k, protein * k, carbs * k, fat * k)

    /** As the food list stores it: whole calories, grams to one decimal. */
    fun rounded() = Nutrition(Math.round(kcal).toDouble(), tenth(protein), tenth(carbs), tenth(fat))

    private fun tenth(v: Double) = Math.round(v * 10) / 10.0
}

/**
 * One ingredient of a recipe: [amount] of [unit] ("g", "tbsp", "piece", or a food's own unit) and what that
 * whole amount holds.
 */
data class Ingredient(val name: String, val amount: Double, val unit: String, val total: Nutrition) {
    /** The same ingredient in another amount. */
    fun withAmount(next: Double): Ingredient =
        if (amount <= 0 || next < 0) this else copy(amount = next, total = total * (next / amount))
}

object Recipes {
    /** What one katori holds when the pot makes [makes] katoris. Null when there is nothing to divide. */
    fun perKatori(items: List<Ingredient>, makes: Double): Nutrition? {
        if (items.isEmpty() || !(makes > 0) || makes.isInfinite()) return null
        return (items.fold(Nutrition()) { sum, i -> sum + i.total } * (1 / makes)).rounded()
    }
}

/**
 * A raw ingredient, per 100 g. [tbspGrams] and [pieceGrams] are set only where a weight is known, so
 * those units are offered only there.
 */
data class RawFood(
    val name: String,
    val words: String,
    val per100: Nutrition,
    val tbspGrams: Double? = null,
    val pieceGrams: Double? = null,
) {
    val units: List<String>
        get() = listOfNotNull("tbsp".takeIf { tbspGrams != null }, "piece".takeIf { pieceGrams != null }, "g")

    fun ingredient(amount: Double, unit: String): Ingredient {
        val grams = when (unit) {
            "tbsp" -> amount * (tbspGrams ?: 0.0)
            "piece" -> amount * (pieceGrams ?: 0.0)
            else -> amount
        }
        return Ingredient(name, amount, unit, per100 * (grams / 100))
    }
}

/*
 * Sources, per 100 g as kcal, protein, carbohydrate, fat. Read in December 2026.
 * USDA FoodData Central, SR Legacy, as mirrored by getfoodfacts.com/food/...-<FDC id>:
 *   oil 167737 (1 tbsp 14 g), ghee 171314, besan 174288, atta 168893, rice 169756, tur dal 172436,
 *   moong 174256, potato 170028 (one small 92 g), onion 170000 (one 110 g), okra 169260, eggplant 169228,
 *   dudhi 169232, cabbage 169335, cauliflower (raw), carrot (raw, one 61 g), peas 170419, capsicum 170427,
 *   milk 171265, dahi 171284, peanuts 172430.
 * USDA FoodData Central, FNDDS 2709719: tomato (one 125 g). USDA NDB 19335 (recipal.com): sugar.
 * Indian Food Composition Tables 2017 (nin.res.in), table 1, kJ / 4.184: paneer L003, jaggery I001.
 * Ghee 1 tbsp 12.8 g: prospre.io, which cites USDA.
 */
object RawFoods {
    private fun raw(
        name: String, words: String, kcal: Double, protein: Double, carbs: Double, fat: Double,
        tbsp: Double? = null, piece: Double? = null,
    ) = RawFood(name, words, Nutrition(kcal, protein, carbs, fat), tbsp, piece)

    val all: List<RawFood> = listOf(
        raw("Oil", "tel peanut sunflower cooking", 884.0, 0.0, 0.0, 100.0, tbsp = 14.0),
        raw("Ghee", "clarified butter", 900.0, 0.0, 0.0, 100.0, tbsp = 12.8),
        raw("Besan", "chickpea gram flour chana lot", 387.0, 22.4, 57.8, 6.7),
        raw("Atta", "wheat flour ghau lot", 340.0, 13.2, 72.0, 2.5),
        raw("Rice, raw", "chokha bhaat chawal", 365.0, 7.1, 80.0, 0.7),
        raw("Tur dal, raw", "toor tuvar arhar pigeon peas", 343.0, 21.7, 62.8, 1.5),
        raw("Moong, raw", "mung mag dal green gram", 347.0, 23.9, 62.6, 1.2),
        raw("Paneer", "cottage cheese", 305.0, 18.9, 2.4, 24.8),
        raw("Potato", "bateta batata aloo", 69.0, 1.7, 15.7, 0.1, piece = 92.0),
        raw("Onion", "dungli kanda pyaz", 40.0, 1.1, 9.3, 0.1, piece = 110.0),
        raw("Tomato", "tameta tamatar", 20.0, 0.8, 4.0, 0.3, piece = 125.0),
        raw("Bhindi", "okra bhinda", 33.0, 1.9, 7.5, 0.2),
        raw("Baingan", "ringan eggplant brinjal", 25.0, 1.0, 5.9, 0.2),
        raw("Dudhi", "lauki bottle gourd", 14.0, 0.6, 3.4, 0.0),
        raw("Cabbage", "kobi", 24.0, 1.2, 5.4, 0.2),
        raw("Cauliflower", "fulavar gobi", 25.0, 1.9, 5.0, 0.3),
        raw("Carrot", "gajar", 41.0, 0.9, 9.6, 0.2, piece = 61.0),
        raw("Green peas", "vatana matar", 81.0, 5.4, 14.4, 0.4),
        raw("Capsicum", "simla marcha green pepper", 20.0, 0.9, 4.6, 0.2),
        raw("Milk, whole", "doodh", 61.0, 3.2, 4.8, 3.3),
        raw("Dahi", "curd yogurt", 61.0, 3.5, 4.7, 3.3),
        raw("Sugar", "khand", 387.0, 0.0, 100.0, 0.0),
        raw("Jaggery", "gol gur", 354.0, 1.9, 84.9, 0.2),
        raw("Peanuts", "singdana mungfali", 567.0, 25.8, 16.1, 49.2),
    )

    fun search(query: String): List<RawFood> {
        val q = query.trim().lowercase()
        return if (q.isEmpty()) all else all.filter { q in it.name.lowercase() || q in it.words }
    }
}

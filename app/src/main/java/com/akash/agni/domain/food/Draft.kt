package com.akash.agni.domain.food

/** What he changed on one line of the confirm list. */
data class Fix(val foodId: Long? = null, val servings: Double? = null, val removed: Boolean = false)

/** One line of the confirm list. [food] null means it is not in his list yet. */
data class DraftLine(
    val key: String,
    val heard: String,
    val food: FoodRef?,
    val servings: Double,
    val choices: List<FoodRef> = emptyList(),
    val sure: Boolean = false,
)

object Draft {
    private val SEPARATORS = Regex("[,;+&\n]")

    /** The parser's items with his changes. Keys follow what was said, so typing more keeps the changes. */
    fun lines(parsed: Parsed, foods: List<FoodRef>, fixes: Map<String, Fix>): List<DraftLine> {
        val byId = foods.associateBy { it.id }
        val seen = HashMap<String, Int>()
        return parsed.items.mapNotNull { item ->
            val heard = item.heard.lowercase()
            val n = seen.merge(heard, 1, Int::plus)
            val key = "$heard#$n"
            val fix = fixes[key]
            if (fix?.removed == true) return@mapNotNull null
            val picked = fix?.foodId?.let(byId::get)
            val food = picked ?: item.food
            DraftLine(
                key = key,
                heard = item.heard,
                food = food,
                servings = fix?.servings ?: item.servings,
                // The first guess stays among the choices, so a wrong pick can be taken back.
                choices = if (picked == null) item.choices
                else (listOfNotNull(item.food) + item.choices).distinctBy { it.id }.filter { it.id != picked.id },
                sure = picked != null || item.sure,
            )
        }
    }

    /** Text that names a list of things, not one search word. */
    fun isList(text: String): Boolean = text.any { it.isDigit() } || SEPARATORS.containsMatchIn(text.trim())

    /** The confirm list shows once something is understood or the text is clearly a list. */
    fun shows(text: String, parsed: Parsed): Boolean = isList(text) || parsed.items.any { it.food != null }

    /** What to search for while he types one food; null for a list. */
    fun searchTerm(text: String): String? =
        if (SEPARATORS.containsMatchIn(text.trim().trimEnd(','))) null
        else foodPhrase(text.trim().trimEnd(',')).takeIf { it.isNotEmpty() }

    /** The words without the amount: "2 katori gathiya" is "gathiya". */
    fun foodPhrase(heard: String): String {
        val words = heard.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val start = words.indexOfFirst { w ->
            !(w.first().isDigit() || w.first() in FoodWords.fractionSigns || w in FoodWords.numberWords ||
                w in Units.words || w in Units.sizes || w == "of" || w == "a" || w == "an" || w == "x")
        }
        return if (start < 0) "" else words.drop(start).joinToString(" ")
    }

    /**
     * A food's alias string with [word] added, so it is understood next time. A comma list from then on,
     * keeping what the old space-separated string already matched.
     */
    fun withAlias(aliases: String, word: String): String {
        val old = if (',' in aliases) aliases.split(',')
        else aliases.split(' ').filter { FoodWords.canon(it.lowercase()) !in FoodAliases.notAlone } + aliases
        return (old + word).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.joinToString(", ")
    }
}

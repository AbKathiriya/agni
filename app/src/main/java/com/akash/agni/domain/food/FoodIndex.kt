package com.akash.agni.domain.food

internal enum class MatchPass { EXACT, SOUND, TYPO }

internal class Match(val food: FoodRef, val choices: List<FoodRef>, val sure: Boolean)

/** Every phrase that can mean a food, built once per parse (his list is about a hundred rows). */
internal class FoodIndex(private val foods: List<FoodRef>) {

    /** [rank]: [OWN] his own food (beats all), [GUESS] (beats the list, never sure), 0 a name, 1 one of our aliases, 2 a database alias. */
    private class Entry(val food: FoodRef, val rank: Int, val order: Int)

    private val exact = HashMap<String, MutableList<Entry>>()
    private val sound = HashMap<String, MutableList<Pair<String, Entry>>>()

    var longest = 1
        private set

    init {
        val byName = foods.associateBy { it.name }
        for (food in foods) {
            val named = if (food.custom) OWN else 0
            add(food.name, food, named)
            // "My bhindi shaak" is what he means by "bhindi shaak".
            if (food.custom && food.name.startsWith("my ", ignoreCase = true)) add(food.name.substring(3), food, OWN)
            val base = food.name.substringBefore('(').trim()
            // "(raw)" and "(no sugar)" say which one it is, so the short name alone is not theirs.
            if (base != food.name && !food.name.endsWith("(no sugar)") && !food.name.endsWith("(raw)")) add(base, food, named)
            // Only whole names he typed outrank the list, not single words split out of them.
            val typed = food.custom && (',' in food.aliases || ' ' !in food.aliases.trim())
            databaseAliases(food.aliases).forEach { add(it, food, if (typed || food.custom && it == food.aliases) OWN else 2) }
        }
        FoodAliases.names.forEach { (name, list) -> byName[name]?.let { f -> list.forEach { add(it, f, 1) } } }
        FoodAliases.guesses.forEach { (phrase, list) ->
            list.mapNotNull { byName[it] }.forEachIndexed { order, f -> add(phrase, f, GUESS, order) }
        }
    }

    private companion object {
        const val GUESS = -1
        const val OWN = -2
    }

    /** A custom food may list aliases with commas; the seeded ones are single words run together. */
    private fun databaseAliases(aliases: String): List<String> =
        if (',' in aliases) aliases.split(',').map { it.trim() }
        else aliases.split(' ').filter { it.isNotBlank() && words(it).none { w -> w in FoodAliases.notAlone } } +
            listOf(aliases)

    private fun words(phrase: String): List<String> =
        Regex("""\d+|[\p{L}\p{M}]+""").findAll(phrase.lowercase())
            .map { it.value }
            .filter { it !in FoodWords.particles }
            .map { if (it.first().isDigit()) it else FoodWords.canon(it) }
            .toList()
            .let { list -> list.filterIndexed { i, w -> !(w == "no" && list.getOrNull(i + 1) != "sugar") } }

    private fun add(phrase: String, food: FoodRef, rank: Int, order: Int = 0) {
        val w = words(phrase)
        if (w.isEmpty() || w.first().first().isDigit()) return
        longest = maxOf(longest, w.size)
        val entry = Entry(food, rank, order)
        exact.getOrPut(w.joinToString(" ")) { mutableListOf() } += entry
        val key = w.joinToString(" ") { FoodWords.soundKey(it) }
        sound.getOrPut(key) { mutableListOf() } += w.joinToString(" ") to entry
    }

    fun find(words: List<String>, pass: MatchPass): Match? {
        val phrase = words.joinToString(" ")
        return when (pass) {
            MatchPass.EXACT -> exact[phrase]?.let { pick(it, words) }
            MatchPass.SOUND -> bySound(words)
            MatchPass.TYPO -> typo(words, phrase)
        }
    }

    /** Same sound is not enough on its own ("toffee" and "tofu"), and the closest spelling wins. */
    private fun bySound(words: List<String>): Match? {
        if (words.first() in FoodWords.numberWords || words.any { it in FoodWords.dishWords }) return null
        val key = words.joinToString(" ") { FoodWords.soundKey(it) }
        val said = words.joinToString(" ") { FoodWords.longVowels(it) }
        val near = sound[key].orEmpty()
            .map { (spelt, entry) -> FoodWords.distance(spelt.split(" ").joinToString(" ") { FoodWords.longVowels(it) }, said) to entry }
            .filter { it.first <= 1 }
        val closest = near.minOfOrNull { it.first } ?: return null
        return pick(near.filter { it.first == closest }.map { it.second }, words)
    }

    /** One wrong letter in a long enough word, and only if it points to one dish. Never sure. */
    private fun typo(words: List<String>, phrase: String): Match? {
        if (phrase.length < 5 || words.first() in FoodWords.numberWords || words.any { it in FoodWords.fillers || it in FoodWords.dishWords }) return null
        val hits = exact.entries.filter { (other, _) ->
            other.length >= 5 && other[0] == phrase[0] && other.count { it == ' ' } == words.size - 1 &&
                FoodWords.distance(other, phrase) == 1
        }
        if (hits.isEmpty()) return null
        val match = pick(hits.flatMap { it.value }, words) ?: return null
        return Match(match.food, match.choices, false)
    }

    private fun pick(entries: List<Entry>, words: List<String>): Match? {
        val best = entries.minOf { it.rank }
        // Among equals, what he logs most; then our preferred order, then the list's.
        val top = entries.filter { it.rank == best }
            .sortedWith(compareByDescending<Entry> { it.food.useCount }.thenBy { it.order })
        val food = top.first().food
        val others = (entries.sortedBy { it.rank }.map { it.food } + related(words))
            .distinctBy { it.id }
            .filter { it.id != food.id }
            .take(4)
        val ambiguous = best == GUESS || ((best == 2 || best == OWN) && top.distinctBy { it.food.id }.size > 1)
        return Match(food, others, !ambiguous)
    }

    /** Foods sharing a word with what he said, most used first: the "did you mean" list. */
    fun related(words: List<String>): List<FoodRef> {
        val wanted = words.filter { it.length > 2 }.toSet()
        return foods.filter { f -> words(f.name + " " + f.aliases).any { it in wanted } }
            .sortedByDescending { it.useCount }
            .take(4)
    }
}

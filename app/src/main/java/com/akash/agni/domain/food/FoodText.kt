package com.akash.agni.domain.food

import java.time.LocalTime

/** The parts of a food-list row the parser needs. [aliases] is the database string, as stored. */
data class FoodRef(
    val id: Long,
    val name: String,
    val aliases: String = "",
    val category: String = "",
    val unit: String = "serving",
    val kcal: Double = 0.0,
    val useCount: Int = 0,
    /** His own food or recipe: it wins over a listed food with the same words. */
    val custom: Boolean = false,
)

/** Same names as `data.Meal` (not imported, it pulls in Room): map with `Meal.valueOf(it.name)`. */
enum class MealName { BREAKFAST, LUNCH, SNACKS, DINNER }

/** [food] null means "not understood": show [heard] and let him pick. [sure] false means ask him to check. */
data class Item(
    val food: FoodRef?,
    val servings: Double,
    val heard: String,
    val choices: List<FoodRef> = emptyList(),
    val sure: Boolean = false,
)

/** [meal] is set only when he names one. */
data class Parsed(val meal: MealName?, val items: List<Item>)

/** Turns "3 rotli, dal, chai" into a list to confirm. Offline; a doubtful match is marked, never guessed silently. */
object FoodText {

    /** [now] only decides what "nasto" (breakfast or snack) means. */
    fun parse(text: String, foods: List<FoodRef>, now: LocalTime): Parsed =
        Parser(text, FoodIndex(foods), now).parse()
}

private class Token(val raw: String, val start: Int, val end: Int) {
    val word = FoodWords.canon(raw)
    val isNumber = raw.first().isDigit() || raw.first() == '.' && raw.length > 1 || raw.first() in FoodWords.fractionSigns
}

private const val POTATO = "Bateta nu shaak"
private val SHAAK_BY_ANOTHER_NAME =
    setOf("Ringan no olo", "Undhiyu", "Chana masala", "Rajma", "Paneer bhurji", "Palak paneer")

private val STAPLES = setOf(
    "Rotli (plain)", "Rotli with ghee", "Bhakhri", "Bajra rotlo", "Jowar rotlo", "Tandoori roti", "Bhaat (steamed rice)",
    "Gujarati dal", "Dal fry", "Gujarati kadhi", "Dahi", "Chaas", "Masala chai", "Idli", "Sambar", "Coconut chutney",
)

private val TOKEN = Regex("""\d+\s*/\s*\d+|\d*\.\d+|\d+|[½¼¾]|[\p{L}\p{M}]+|[,;\n+&|•/*×.]""")
private val HARD = setOf(",", ";", "\n", "+", "&", "|", "•", "/", ".")

/** A count (and maybe a unit) read before or after a food. */
private class Amount(val value: Double, val unit: String?, val vague: Boolean, val start: Int, val end: Int)

private class Parser(private val text: String, private val index: FoodIndex, private val now: LocalTime) {
    private val tokens = TOKEN.findAll(text.lowercase()).map { Token(it.value, it.range.first, it.range.last + 1) }.toList()
    private val items = mutableListOf<Item>()
    private var meal: MealName? = null
    private var pending: Amount? = null

    /** Where the last food's words ended: a food starting right there had nothing between them. */
    private var foodEnd = -1
    private var foodStaple = false

    /** Token range of words not understood yet. */
    private var unknownFrom = -1
    private var unknownTo = -1

    fun parse(): Parsed {
        var i = 0
        while (i < tokens.size) i = step(i)
        endSegment()
        return Parsed(meal, items)
    }

    private fun step(i: Int): Int {
        val t = tokens[i]
        if (t.raw in HARD) {
            endSegment()
            return i + 1
        }
        // "ghee vagar", "I didn't have rice": the whole clause is shown to him and nothing is logged.
        negated(i)?.let { end ->
            endSegment()
            items += Item(null, 1.0, slice(i, end), emptyList(), false)
            return end
        }
        // "no ghee" must never log ghee: keep both words together for him to see.
        if (t.raw == "no" || t.raw == "without") {
            val hit = match(i + 1)
            if (match(i) == null && hit != null) {
                endSegment()
                items += Item(null, 1.0, slice(i, hit.second), emptyList(), false)
                return hit.second
            }
        }
        if ("${t.word} ${tokens.getOrNull(i + 1)?.word}" in FoodWords.otherDishes) {
            flushUnknown()
            unknownFrom = i
            unknownTo = i + 2
            flushUnknown()
            return i + 2
        }
        match(i)?.let { (found, next) -> return food(i, next, found) }
        mealAt(i)?.let { return it }
        amountAt(i)?.let { amount ->
            flushUnknown()
            dropPending()
            pending = amount
            return amount.end
        }
        if (t.word in FoodWords.fillers || t.raw in FoodWords.fillers || t.raw == "*" || t.raw == "×") {
            flushUnknown()
            return i + 1
        }
        if (unknownFrom < 0) unknownFrom = i
        unknownTo = i + 1
        return i + 1
    }

    /** Where the clause starting at [i] ends, if it says something was not eaten. */
    private fun negated(i: Int): Int? {
        fun breaks(k: Int) = tokens[k].raw in HARD || tokens[k].raw in FoodWords.clauseWords
        if (i > 0 && !breaks(i - 1) || breaks(i)) return null
        var end = i
        var not = false
        while (end < tokens.size && !breaks(end)) {
            val w = tokens[end].raw
            if (w in FoodWords.negations || w == "did" && word(end + 1) == "not") not = true
            end++
        }
        return end.takeIf { not }
    }

    /** The word that says what kind of dish follows [from], past "nu", "no" and the like. */
    private fun headAfter(from: Int): Int {
        var j = from
        while (word(j) in FoodWords.particles ||
            word(j) == "no" && tokens.getOrNull(j + 1)?.word.let { it == "shaak" || it == "halwa" || it == "pak" }
        ) j++
        return j
    }

    private fun isShaak(food: FoodRef) = "shaak" in food.name.lowercase() || food.name in SHAAK_BY_ANOTHER_NAME

    private fun saysShaak(from: Int, to: Int) = tokens.subList(from, to).any { it.word == "shaak" }

    /** Longest food phrase starting at [i]: exact spelling first, then sound, then one typo. */
    private fun match(i: Int): Pair<Match, Int>? {
        if (i >= tokens.size || tokens[i].isNumber) return null
        val words = mutableListOf<String>()
        val ends = mutableListOf<Int>()
        var j = i
        while (j < tokens.size && words.size < index.longest && tokens[j].raw !in HARD) {
            val t = tokens[j]
            val skip = t.raw in FoodWords.particles || (t.raw == "no" && tokens.getOrNull(j + 1)?.word != "sugar")
            if (!(skip && words.isNotEmpty())) {
                words += if (t.isNumber) t.raw else t.word
                ends += j + 1
            }
            j++
        }
        for (pass in MatchPass.entries) {
            for (n in words.size downTo 1) {
                index.find(words.subList(0, n), pass)?.let { return it to ends[n - 1] }
            }
        }
        return null
    }

    private fun food(from: Int, matched: Int, found: Match): Int {
        var next = matched
        var match = found
        // "banana milkshake" is not a banana, "kela nu shaak" is not a banana either.
        val h = headAfter(next)
        val head = tokens.getOrNull(h)
        val dish = head != null && head.word in FoodWords.dishWords && match(h) == null
        val otherShaak = h > next && head?.word == "shaak" && !isShaak(match.food)
        val followed = dish || otherShaak
        // "karela shaak" is not the usual shaak.
        val described = unknownFrom >= 0 && unknownTo == from && tokens[from].word in FoodWords.genericHeads
        if (followed || described) {
            if (unknownFrom < 0) unknownFrom = from
            unknownTo = if (followed) h + 1 else next
            return unknownTo
        }
        // "kobi bataka nu shaak" is one dish of two vegetables; "bhinda nu shaak" leaves no "nu shaak" behind.
        if (isShaak(match.food) && !saysShaak(from, next)) {
            if (head?.word == "shaak") {
                next = h + 1
            } else {
                match(next)?.let { (second, to) ->
                    val after = headAfter(to)
                    val end = if (tokens.getOrNull(after)?.word == "shaak") after + 1 else to
                    if (isShaak(second.food) && saysShaak(next, end)) {
                        val (main, other) = if (match.food.name == POTATO) second.food to match.food else match.food to second.food
                        match = Match(main, (listOf(other) + match.choices).distinctBy { it.id }.filter { it.id != main.id }, false)
                        next = end
                    }
                }
            }
        }
        flushUnknown()
        val amount = pending
        pending = null
        var start = from
        if (amount != null) start = amount.start
        var value = amount?.value
        var unit = amount?.unit
        var vague = amount?.vague ?: false
        var end = next

        // "one rotli and a half", but not "rotli and a half katori dal".
        andHalf(next)?.let { j ->
            if (word(j) !in Units.words && match(j) == null) {
                value = (value ?: 1.0) + 0.5
                end = j
            }
        }

        // "rotli x3", "dal 2 katori": an amount after the food belongs to it unless another food follows.
        val after = amountAt(end)
        val times = word(end) == "x" || word(end) == "*" || word(end) == "×"
        if (after != null && (times || match(after.end) == null)) {
            if (amount == null || times) {
                value = if (times && amount != null) amount.value * after.value else after.value
                unit = after.unit ?: unit
                vague = vague || after.vague
                end = after.end
            }
        }
        // Nothing said about how much is one serving, whatever the food is sold by.
        // "2 egg omelette" is one omelette of two eggs, not two omelettes.
        if ("(2 eggs)" in match.food.name && tokens[from].word == "egg") value = value?.let { it / 2 }

        var food = match.food
        var choices = match.choices
        // "100 g paneer": when he has to check anyway, offer first the food that is sold that way.
        if (!match.sure && value != null && !Units.servings(value, unit, food.unit).second) {
            choices.firstOrNull { Units.servings(value, unit, it.unit).second }?.let { better ->
                choices = listOf(food) + (choices - better)
                food = better
            }
        }
        val (servings, converted) = value?.let { Units.servings(it, unit, food.unit) } ?: (1.0 to true)
        // Two foods with nothing between them may be one dish we don't know ("batata vada"): check both.
        // Not two parts of an everyday meal ("dal bhaat", "rotli shaak"), which people say in one breath.
        val staple = food.name in STAPLES || isShaak(food) && tokens.subList(from, next).any { it.word == "shaak" || it.word == "olo" }
        val touching = from == foodEnd && !(staple && foodStaple)
        if (touching) items[items.lastIndex] = items.last().copy(sure = false)
        items += Item(food, servings, slice(start, end), choices.take(4), match.sure && converted && !vague && !touching)
        foodEnd = next
        foodStaple = staple
        return end
    }

    private fun mealAt(i: Int): Int? {
        val w = tokens[i].word
        val found = when (w) {
            "breakfast" -> MealName.BREAKFAST
            "lunch" -> MealName.LUNCH
            "snack" -> MealName.SNACKS
            "dinner", "supper" -> MealName.DINNER
            "nasto", "nashta", "nasta" -> if (now.hour < 11) MealName.BREAKFAST else MealName.SNACKS
            else -> return null
        }
        flushUnknown()
        if (meal == null) meal = found
        return i + 1
    }

    private fun word(i: Int): String? = tokens.getOrNull(i)?.raw

    private fun numberAt(i: Int): Pair<Double, Int>? {
        val t = tokens.getOrNull(i) ?: return null
        val w = t.raw
        if (t.isNumber) {
            var value = FoodWords.number(w) ?: return null
            var next = i + 1
            // "1 1/2", "1½"
            val frac = word(next)
            if (frac != null && ('/' in frac || frac[0] in FoodWords.fractionSigns)) {
                FoodWords.number(frac)?.let { value += it; next++ }
            }
            return value to next
        }
        if (w == "a" || w == "an") {
            // "a half", "a couple of", "a quarter"
            numberAt(i + 1)?.let { return it }
            return 1.0 to i + 1
        }
        if (w == "pav" || w == "paav") {
            // "pav" is a quarter only before a unit; otherwise it is the bread.
            return if (word(i + 1) in Units.words) 0.25 to i + 1 else null
        }
        val value = FoodWords.numberWords[w] ?: return null
        var next = i + 1
        // "paune be" is a quarter less than two, "sava be" a quarter more.
        if (value == 0.75 || value == 1.25) {
            FoodWords.numberWords[word(next)]?.takeIf { it >= 1 }?.let { return it + (value - 1) to next + 1 }
        }
        if (w == "couple" && word(next) == "of") next++
        if (w == "half" && (word(next) == "a" || word(next) == "an")) next++
        return value to next
    }

    private fun amountAt(i: Int): Amount? {
        var j = i
        val times = word(j) == "x" || word(j) == "*" || word(j) == "×"
        if (times) j++
        var value: Double? = null
        var vague = false
        // "2 to 3 rotli": take the higher and let him check.
        numberAt(j)?.let { (_, next) ->
            if (word(next) == "to" || word(next) == "or") {
                if (numberAt(next + 1) != null) {
                    j = next + 1
                    vague = true
                }
            }
        }
        numberAt(j)?.let { (v, next) ->
            if (word(j) in FoodWords.unclearNumbers) vague = true
            value = v
            j = next
            andHalf(j)?.let { value = v + 0.5; j = it }
            // "2x"
            if (word(j) == "x" && numberAt(j + 1) == null) j++
        }
        // "big bowl", "a small banana": the size is noted, the number kept.
        if (word(j) in Units.sizes && (word(j + 1) in Units.words || match(j + 1) != null) && match(j) == null) {
            if (word(j) != "medium") vague = true
            if (value == null) value = 1.0
            j++
        }
        var unit: String? = null
        if (word(j) in Units.words && !(value == null && match(j) != null)) {
            unit = Units.words.getValue(word(j)!!)
            j++
            andHalf(j)?.let { value = (value ?: 1.0) + 0.5; j = it }
            if (word(j) == "of") j++
        }
        if (value == null && unit == null) return null
        return Amount(value ?: 1.0, unit, vague, i, j)
    }

    private fun andHalf(i: Int): Int? {
        if (word(i) != "and") return null
        var j = i + 1
        if (word(j) == "a") j++
        return if (word(j) == "half") j + 1 else null
    }

    private fun slice(from: Int, to: Int) = text.substring(tokens[from].start, tokens[to - 1].end).trim()

    private fun flushUnknown() {
        if (unknownFrom < 0) return
        val amount = pending
        pending = null
        val words = tokens.subList(unknownFrom, unknownTo).map { it.word }
        val value = amount?.value ?: 1.0
        items += Item(null, value, slice(amount?.start ?: unknownFrom, unknownTo), index.related(words), false)
        unknownFrom = -1
    }

    /** An amount that never met a food is still something he said. */
    private fun dropPending() {
        val amount = pending ?: return
        items += Item(null, amount.value, slice(amount.start, amount.end), emptyList(), false)
        pending = null
    }

    private fun endSegment() {
        flushUnknown()
        dropPending()
    }
}

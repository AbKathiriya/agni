package com.akash.agni.domain.food

/** Spelling, number and filler words for English plus romanized Gujarati and Hindi. */
internal object FoodWords {

    private val synonyms: Map<String, String> = buildMap {
        fun add(to: String, vararg from: String) = from.forEach { put(it, to) }
        add("rotli", "roti", "rotis", "rotlis", "rotali", "chapati", "chapatis", "chapatti", "chapattis", "chappati", "phulka", "phulkas", "fulka", "fulkas")
        add("rotlo", "rotla", "rotlas")
        add("bhindi", "bhinda")
        add("bateta", "batata", "bataka")
        add("halwa", "halwo", "halvo", "halva")
        add("shaak", "shak", "saak", "sabzi", "sabji", "subji", "subzi", "sabzee")
        add("bhaat", "bhat", "rice", "chawal", "chaval")
        add("dal", "daal", "dhal", "dall")
        add("dahi", "curd", "curds", "yogurt", "yoghurt", "yogourt")
        add("chaas", "chas", "chaach", "chach", "chhas", "chaash", "chhaas", "buttermilk")
        add("chai", "chay", "chaai", "tea", "teas")
        add("khichdi", "khichri", "khichadi", "kichadi", "khichari", "kichdi", "kitchari", "kichari")
        add("thepla", "thepala", "theplas")
        add("dhokla", "dhokra", "dhoklas", "dhokras")
        add("egg", "eggs", "anda", "ande", "eggz")
        add("mung", "moong")
        add("shambar", "sambar", "sambhar", "sambaar")
        add("idli", "idly", "idlis")
        add("bhaji", "bhajji")
        add("chole", "chhole", "choley")
        add("aloo", "alu", "aalu", "aaloo")
        add("baingan", "bengan", "baigan")
        add("chutney", "chatni", "chutny")
        add("oats", "oat")
        add("fries", "fry's")
    }

    /** One spelling per word; applied to the food list and to what he says, so both sides agree. */
    fun canon(word: String): String {
        synonyms[word]?.let { return it }
        val one = if (word.length > 3 && word.endsWith("s") && !word.endsWith("ss") && word !in keepS) word.dropLast(1) else word
        return synonyms[one] ?: one
    }

    private val keepS = setOf("chaas", "oats", "fries", "glass", "hummus", "nachos")

    /** A rough sound key for romanized words, so "bhindee", "handwo" and "poori" still match. */
    fun soundKey(word: String): String {
        var k = longVowels(word).replace("ph", "f").replace('w', 'v').replace('z', 'j')
        k = k.replace(Regex("""(.)\1+"""), "$1")
        k = k.replace(Regex("""(?<=[bcdfgjkpqstv])h"""), "")
        if (k.length > 3 && k.last() in "aeiouy") k = k.dropLast(1)
        return k
    }

    fun longVowels(word: String) = word.replace("aa", "a").replace("ee", "i").replace("oo", "u")

    /** Edit distance, with a swap of neighbours counted as one. */
    fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    const val fractionSigns = "½¼¾"

    fun number(s: String): Double? = when {
        s == "½" -> 0.5
        s == "¼" -> 0.25
        s == "¾" -> 0.75
        '/' in s -> {
            val (a, b) = s.split('/').map { it.trim().toDouble() }
            if (b == 0.0) null else a / b
        }
        else -> s.toDoubleOrNull()
    }

    val numberWords: Map<String, Double> = buildMap {
        fun add(v: Double, vararg w: String) = w.forEach { put(it, v) }
        add(0.25, "quarter")
        add(0.5, "half", "aadhi", "aadha", "aadho", "adha", "adho", "ardha", "addha")
        add(0.75, "paune", "pona", "poni")
        add(1.25, "sava", "sawa", "savva")
        add(1.0, "one", "ek")
        add(1.5, "dodh", "dedh", "dodho", "derh")
        add(2.0, "two", "be", "bey", "do", "couple")
        add(2.5, "dhai", "adhai", "adhi")
        add(3.0, "three", "tran", "teen", "tin")
        add(4.0, "four", "char", "chaar")
        add(5.0, "five", "panch", "paanch", "pach")
        add(6.0, "six", "chha", "che", "chhe", "chey")
        add(7.0, "seven", "saat", "sat")
        add(8.0, "eight", "aath", "ath")
        add(9.0, "nine", "nav", "nau")
        add(10.0, "ten", "das", "dus")
        add(11.0, "eleven", "gyarah", "agiyar")
        add(12.0, "twelve", "dozen", "barah")
    }

    /** "adhi" is typed for both half and two and a half, so he is asked to check it. */
    val unclearNumbers = setOf("adhi")

    /** A clause with one of these says what he did not eat, or ate without: nothing in it is logged. */
    val negations = setOf("vagar", "nathi", "didnt", "didn")

    /** These start a new clause, so a "not" on one side leaves the other alone. */
    val clauseWords = setOf("and", "ane", "aur", "but")

    /** Words that carry no food: they also end a run of unknown words. */
    val fillers = setOf(
        "and", "with", "ane", "sathe", "saathe", "aur", "plus", "n", "also", "then", "in", "of", "for", "at", "on", "the", "my", "some",
        "i", "had", "ate", "have", "eaten", "got", "just", "please", "add", "log", "was", "were", "me", "it",
        "today", "tonight", "like", "little", "bit", "extra", "mane", "joiye", "leftover", "fresh", "hot", "um", "uh", "after", "that", "evening", "homemade",
        "maine", "mai", "mein", "hu", "khayu", "khadhu", "khadha", "khaya", "khaye", "pidhi", "pidhu", "piya",
        "a", "an", "x",
    )

    /** Gujarati "of" words: "bhindi nu shaak" and "bhindi shaak" are the same dish. */
    val particles = setOf("nu", "nun", "ni", "na")

    /** A word after a food that turns it into another dish. */
    val dishWords = setOf(
        "milkshake", "shake", "smoothie", "juice", "chip", "wafer", "cake", "icecream", "halwa", "paratha", "parantha",
        "sandwich", "curry", "soup", "lassi", "sheera", "shira", "bhajiya", "bhajia", "pakora", "pakoda", "roll", "wrap",
        "pak", "paak", "pie", "bar", "biscuit", "cookie", "chunk", "kheer", "raita", "korma", "kofta", "puff", "oil", "powder", "flour",
        "pudding", "dhokli", "vada", "pav", "tikki", "cutlet", "frankie", "manchurian", "pulp",
    )

    /** Dishes not in the list whose last word alone is: they stay whole. */
    val otherDishes = setOf("fruit salad", "bateta vada", "dahi vada")

    /** Words that name a whole family, so an unknown word in front makes a different dish. */
    val genericHeads = setOf(
        "shaak", "dal", "chutney", "athanu", "paneer", "milk", "pizza", "burger", "noodle", "dosa", "puri", "naan",
        "khichdi", "pasta", "biryani", "chai", "coffee",
    )
}

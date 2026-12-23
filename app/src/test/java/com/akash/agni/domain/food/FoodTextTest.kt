package com.akash.agni.domain.food

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalTime

/** The real food list. Read by hand because org.json is only a stub in Android unit tests. */
private val FOODS: List<FoodRef> = run {
    val file = listOf("src/main/assets/foods.json", "app/src/main/assets/foods.json").map(::File).first { it.exists() }
    fun field(o: String, key: String) = Regex("\"$key\"\\s*:\\s*(\"([^\"]*)\"|[0-9.]+)").find(o)
        ?.let { it.groups[2]?.value ?: it.groupValues[1] } ?: ""
    Regex("""\{[^{}]*\}""").findAll(file.readText()).mapIndexed { i, m ->
        val o = m.value
        FoodRef(i + 1L, field(o, "n"), field(o, "a"), field(o, "c"), field(o, "u"), field(o, "k").toDouble())
    }.toList()
}

private val NOON = LocalTime.of(12, 0)

private val MINE = FOODS +
    FoodRef(500, "My bhindi shaak", "", "My foods", "katori", 120.0, custom = true) +
    FoodRef(501, "Dal", "", "My foods", "katori", 90.0, custom = true)

/** What the review of the first parser found. */
private val REVIEWED: List<Pair<String, String>> = listOf(
    // one dish, not two sure foods
    "batata vada" to "?batata vada=1",
    "bateta vada" to "?bateta vada=1",
    "bataka vada" to "?bataka vada=1",
    "dahi vada" to "?dahi vada=1",
    "curd vada" to "?curd vada=1",
    "bateta poha" to "Poha=1",
    "batata poha" to "Poha=1",
    "ringan bharta" to "Ringan no olo=1",
    "kela shaak" to "~Banana=1; ~Mixed veg shaak=1",
    "banana almonds" to "~Banana=1; ~Almonds=1",
    "samosa chai" to "~Samosa=1; ~$CHAI=1",
    "poha dahi" to "~Poha=1; ~Dahi=1",
    "bhindi bhaat" to "~Bhindi nu shaak=1; ~$RICE=1",
    "samosa, chai" to "Samosa=1; $CHAI=1",
    "samosa and chai" to "Samosa=1; $CHAI=1",
    "samosa ane chai" to "Samosa=1; $CHAI=1",
    "samosa sathe chai" to "Samosa=1; $CHAI=1",
    "samosa 2 jalebi" to "Samosa=1; Jalebi=2",
    // the ingredient is not the dish
    "dudhi no halwo" to "?dudhi no halwo=1",
    "dudhi halvo" to "?dudhi halvo=1",
    "doodh pak" to "?doodh pak=1",
    "doodh paak" to "?doodh paak=1",
    "kela nu shaak" to "?kela nu shaak=1",
    "kela no shaak" to "?kela no shaak=1",
    "rotli nu shaak" to "?rotli nu shaak=1",
    // two vegetables, one shaak
    "kobi bataka nu shaak" to "~Kobi nu shaak=1",
    "tindora bataka nu shaak" to "~Tindora nu shaak=1",
    "bataka tindora nu shaak" to "~Tindora nu shaak=1",
    "ringan bateta nu shaak" to "~Ringan nu shaak=1",
    "bhinda bataka nu shaak" to "~Bhindi nu shaak=1",
    "kobi, bataka nu shaak" to "Kobi nu shaak=1; Bateta nu shaak=1",
    // without, and not eaten
    "ghee vagar" to "?ghee vagar=1",
    "vagar ghee" to "?vagar ghee=1",
    "rotli, ghee vagar" to "$ROTLI=1; ?ghee vagar=1",
    "khand vagar ni chai" to "?khand vagar ni chai=1",
    "rotli nathi khadhi" to "?rotli nathi khadhi=1",
    "did not eat rice" to "?did not eat rice=1",
    "i didn't have dal" to "?i didn't have dal=1",
    "dal and didnt eat rice" to "$DAL=1; ?didnt eat rice=1",
    // spelling, and no "nu shaak" left over
    "bhinda nu shaak" to "Bhindi nu shaak=1",
    "bhinda shaak" to "Bhindi nu shaak=1",
    "bataka nu shaak" to "Bateta nu shaak=1",
    "batata nu shaak" to "Bateta nu shaak=1",
    "dudhi nu shaak" to "Dudhi chana dal nu shaak=1",
    // amounts
    "2 tbsp ghee" to "Ghee=6",
    "3 tsp peanut butter" to "Peanut butter=1",
    "2 tbsp coconut chutney" to "Coconut chutney=1",
    "paune katori dal" to "$DAL=0.75",
    "sava rotli" to "$ROTLI=1.25",
    "dodh rotli" to "$ROTLI=1.5",
    "paune be rotli" to "$ROTLI=1.75",
    "adhi rotli" to "~$ROTLI=2.5",
    "ardha rotli" to "$ROTLI=0.5",
)

private val OWN_FIRST: List<Pair<String, String>> = listOf(
    "bhindi shaak" to "My bhindi shaak=1",
    "bhindi nu shaak" to "My bhindi shaak=1",
    "bhinda nu shaak" to "My bhindi shaak=1",
    "my bhindi shaak" to "My bhindi shaak=1",
    "dal" to "Dal=1",
)

/**
 * One expected item: "Name=servings", "~Name=servings" when he must check it, "?words=servings" when
 * not understood.
 */
private fun describe(item: Item): String {
    val n = if (item.servings == Math.floor(item.servings)) item.servings.toInt().toString() else item.servings.toString()
    return when {
        item.food == null -> "?${item.heard.lowercase()}=$n"
        item.sure -> "${item.food.name}=$n"
        else -> "~${item.food.name}=$n"
    }
}

private fun run(text: String, foods: List<FoodRef> = FOODS, now: LocalTime = NOON): String {
    val p = FoodText.parse(text, foods, now)
    return (p.meal?.let { "${it.name}: " } ?: "") + p.items.joinToString("; ", transform = ::describe)
}

private const val ROTLI = "Rotli (plain)"
private const val DAL = "Gujarati dal"
private const val CHAI = "Masala chai"
private const val RICE = "Bhaat (steamed rice)"
private const val GREEK = "Greek yogurt"

private val SENTENCES: List<Pair<String, String>> = listOf(
    // the example and its spoken and typed shapes
    "3 rotli, dal, chai" to "$ROTLI=3; $DAL=1; $CHAI=1",
    "2 rotli dal chai" to "$ROTLI=2; $DAL=1; $CHAI=1",
    "three rotlis and dal and tea" to "$ROTLI=3; $DAL=1; $CHAI=1",
    "tran rotli ane dal" to "$ROTLI=3; $DAL=1",
    "teen roti aur dal" to "$ROTLI=3; $DAL=1",
    "be chapati + dahi" to "$ROTLI=2; Dahi=1",
    "do phulka\nek katori dal" to "$ROTLI=2; $DAL=1",
    "char rotli, panch puri" to "$ROTLI=4; Puri=5",
    "chaar thepla" to "Methi thepla=4",
    "3 rotli with dudhi chana" to "$ROTLI=3; Dudhi chana dal nu shaak=1",
    "3 rotli with dal palak" to "$ROTLI=3; ~$DAL=1",
    "3 rotli with bhindi" to "$ROTLI=3; Bhindi nu shaak=1",
    "3 rotli, bhindi nu shaak" to "$ROTLI=3; Bhindi nu shaak=1",
    "3 rotli bhindi sabzi" to "$ROTLI=3; Bhindi nu shaak=1",
    "3 rotli with aloo baingan" to "$ROTLI=3; ~Ringan nu shaak=1",
    "3 rotli with paneer sabzi" to "$ROTLI=3; ~Paneer bhurji=1",
    "3 rotli with mung dal" to "$ROTLI=3; ~Dal fry=1",
    "3 rotli with moong dal" to "$ROTLI=3; ~Dal fry=1",
    "3 rotli and bateta nu shaak" to "$ROTLI=3; Bateta nu shaak=1",
    "2 rotli ringan no olo" to "$ROTLI=2; Ringan no olo=1",
    // his usual food
    "banana milkshake with nuts" to "?banana milkshake=1; ~Almonds=1",
    "methi thepla" to "Methi thepla=1",
    "2 methi theplas and dahi" to "Methi thepla=2; Dahi=1",
    "2 methi thepala with curd" to "Methi thepla=2; Dahi=1",
    "air-fried samosa" to "~Samosa=1",
    "2 air fried samosas" to "~Samosa=2",
    "veg khichdi" to "~Khichdi=1",
    "ek katori khichri and kadhi" to "Khichdi=1; Gujarati kadhi=1",
    "kichadi" to "Khichdi=1",
    "vaghareli khichdi" to "Vaghareli khichdi=1",
    "4 dhokla" to "Khaman dhokla=4",
    "dhokra" to "Khaman dhokla=1",
    "poha" to "Poha=1",
    "a plate of poha and chai" to "Poha=1; $CHAI=1",
    "2 boiled eggs" to "Boiled egg=2",
    "two eggs" to "Boiled egg=2",
    "greek yogurt" to "$GREEK=1",
    "150 g greek yogurt" to "$GREEK=1",
    "300 grams greek yoghurt" to "$GREEK=2",
    "soya chunks" to "?soya chunks=1",
    "soya chunks with rice" to "?soya chunks=1; $RICE=1",
    "whey in milk" to "Whey protein=1; Milk (whole)=1",
    "1 scoop whey in 1 glass milk" to "Whey protein=1; Milk (whole)=1",
    "2 scoops of whey protein with milk" to "Whey protein=2; Milk (whole)=1",
    "protein shake" to "Whey protein=1",
    // eating out
    "2 slices veg pizza and a coke" to "Veg pizza=2; Soft drink=1",
    "3 slices of pizza" to "~Veg pizza=3",
    "paneer tikka, 2 butter naan, dal makhani" to "Paneer tikka=1; Butter naan=2; Dal makhani=1",
    "veg biryani" to "Veg biryani=1",
    "hakka noodles and veg fried rice" to "Hakka noodles=1; Veg fried rice=1",
    "masala dosa and sambar" to "Masala dosa=1; Sambar=1",
    "3 idli sambhar chutney" to "Idli=3; Sambar=1; ~Coconut chutney=1",
    "pani puri" to "Pani puri=1",
    "6 pani puri" to "Pani puri=1",
    "12 golgappa" to "Pani puri=2",
    "pav bhaji" to "Pav bhaji=1",
    "2 pav" to "?2 pav=2",
    "veg burger and french fries" to "Veg burger=1; French fries=1",
    "pasta" to "~Pasta arrabbiata=1",
    "white sauce pasta and garlic bread" to "Pasta alfredo=1; Garlic bread=1",
    "gujarati thali" to "Gujarati thali (full)=1",
    "margherita pizza 2 slices" to "Margherita pizza=2",
    // amounts
    "half katori dal" to "$DAL=0.5",
    "1/2 katori rice" to "$RICE=0.5",
    "½ katori bhaat" to "$RICE=0.5",
    "1½ rotli" to "$ROTLI=1.5",
    "1 1/2 katori dal" to "$DAL=1.5",
    "1.5 katori chawal" to "$RICE=1.5",
    "one and a half rotli" to "$ROTLI=1.5",
    "1 and a half katori khichdi" to "Khichdi=1.5",
    "aadhi katori dal" to "$DAL=0.5",
    "adha glass chaas" to "Chaas=0.5",
    "dodh rotli" to "$ROTLI=1.5",
    "dedh katori rajma" to "Rajma=1.5",
    "quarter plate upma" to "Upma=0.25",
    "pav katori shrikhand" to "Shrikhand=0.25",
    "a rotli" to "$ROTLI=1",
    "couple of gulab jamun" to "Gulab jamun=2",
    "a couple of jalebis" to "Jalebi=2",
    "rotli x3" to "$ROTLI=3",
    "2x samosa" to "Samosa=2",
    "samosa x 2" to "Samosa=2",
    "rotli 3, dal 1" to "$ROTLI=3; $DAL=1",
    "dal 2 katori" to "$DAL=2",
    "2 bowls dal" to "$DAL=2",
    "a bowl of kadhi" to "Gujarati kadhi=1",
    "small katori rice" to "~$RICE=1",
    "big bowl of poha" to "~Poha=1",
    "2 cups chai" to "$CHAI=2",
    "a glass of chai" to "~$CHAI=1",
    "1 tbsp pickle" to "Athanu (pickle)=1",
    "2 spoons peanut butter" to "Peanut butter=2",
    "1 tsp ghee" to "Ghee=1",
    "100 g paneer" to "~Paneer (raw)=1",
    "200 g dal" to "~$DAL=1",
    "200 grams raw paneer" to "Paneer (raw)=2",
    "100g tofu" to "Tofu=1",
    "2 fafda" to "~Fafda=2",
    "100 grams chevdo" to "Chevdo=2",
    "10 almonds" to "Almonds=1",
    "2 beers" to "Beer=2",
    // words between, meals and spelling
    "for lunch 3 rotli and dal" to "LUNCH: $ROTLI=3; $DAL=1",
    "dinner: khichdi, kadhi, papad" to "DINNER: Khichdi=1; Gujarati kadhi=1; Papad (roasted)=1",
    "I had 2 thepla for breakfast" to "BREAKFAST: Methi thepla=2",
    "snacks khakhra and chai" to "SNACKS: Khakhra=1; $CHAI=1",
    "2 rotli with ghee" to "Rotli with ghee=2",
    "3 ghee rotli" to "Rotli with ghee=3",
    "rotli without ghee" to "$ROTLI=1",
    "dal without ghee" to "$DAL=1; ?without ghee=1",
    "chai with sugar" to "$CHAI=1",
    "chai without sugar" to "Chai (no sugar)=1",
    "no sugar chai" to "Chai (no sugar)=1",
    "dal bhaat" to "$DAL=1; $RICE=1",
    "dal rice" to "$DAL=1; $RICE=1",
    "curd rice" to "Dahi=1; $RICE=1",
    "roti sabzi" to "$ROTLI=1; Mixed veg shaak=1",
    "bread butter" to "Brown bread=1; ?butter=1",
    "2 rotli, karela nu shaak" to "$ROTLI=2; ?karela nu shaak=1",
    "mango lassi" to "?mango lassi=1",
    "apple juice" to "?apple juice=1",
    "banana chips and chai" to "?banana chips=1; $CHAI=1",
    "2 aloo paratha with dahi" to "?2 aloo paratha=2; Dahi=1",
    "2 rotli, gajar halwa" to "$ROTLI=2; ?gajar halwa=1",
    "quinoa salad bowl" to "?quinoa=1; Kachumber salad=1",
    "avocado" to "?avocado=1",
    "toffee" to "?toffee=1",
    "vada pav" to "?vada pav=1",
    "shake" to "?shake=1",
    "2 paneer paratha" to "?2 paneer paratha=2",
    "bhindee and rotlee" to "Bhindi nu shaak=1; $ROTLI=1",
    "handwo" to "Handvo=1",
    "samsoa" to "~Samosa=1",
    "undhiu" to "~Undhiyu=1",
    "2 khandvi" to "Khandvi=2",
    "chaas and papad" to "Chaas=1; Papad (roasted)=1",
    "uh I had like two rotli and a little dal" to "$ROTLI=2; $DAL=1",
    "rotli and a half" to "$ROTLI=1.5",
    "2 rotli and a half katori dal" to "$ROTLI=2; $DAL=0.5",
    "2 to 3 rotli" to "~$ROTLI=3",
    "a small banana" to "~Banana=1",
    "a handful of peanuts" to "~Roasted peanuts=1",
    "2 egg omelette" to "Omelette (2 eggs)=1",
    "2 omelettes" to "Omelette (2 eggs)=2",
    "4 eggs bhurji" to "Egg bhurji (2 eggs)=2",
    "dal dhokli" to "?dal dhokli=1",
    "black coffee" to "?black coffee=1",
    "fruit salad" to "?fruit salad=1",
    "masala poha and adrak chai" to "Poha=1; $CHAI=1",
    "yesterday 2 rotli" to "?yesterday=1; $ROTLI=2",
    "" to "",
)

/** Said on the left, must never come back as the food on the right. */
private val MUST_NOT: List<Pair<String, String>> = listOf(
    "rotlo" to ROTLI, "bajra rotlo" to "Jowar rotlo", "rotli" to "Bajra rotlo", "puri" to "Pani puri",
    "pani puri" to "Puri", "dal makhani" to DAL, "dal" to "Dal makhani", "butter naan" to "Peanut butter",
    "peanut butter" to "Butter naan", "butter" to "Peanut butter", "butter" to "Butter naan", "bread butter" to "Peanut butter",
    "handvo" to "Khandvi", "khandvi" to "Handvo", "kadhi" to "Kachori", "kachori" to "Kachumber salad",
    "tofu" to "Fafda", "toffee" to "Tofu", "pav" to "Pav bhaji", "pasta" to "Patra", "patra" to "Pasta arrabbiata",
    "dosa" to "Samosa", "samosa" to "Plain dosa", "chana" to "Masala chai", "chai" to "Chai (no sugar)",
    "milk" to "Oats with milk", "banana milkshake" to "Banana", "apple juice" to "Apple", "soya chunks" to "Tofu",
    "egg curry" to "Boiled egg", "egg bhurji" to "Paneer bhurji", "paneer bhurji" to "Egg bhurji (2 eggs)",
    "poha" to "Puri", "papdi" to "Papad (roasted)", "water" to "Medu vada", "lassi" to "Chaas",
    "bhel" to "Beer", "rajma" to "Dal fry", "sev mamra" to "Sev tameta nu shaak", "aloo paratha" to "Bateta nu shaak",
    "coffee" to "Masala chai", "chocolate milk" to "Milk (whole)", "jeera rice" to RICE, "fried rice" to RICE,
    "brown rice" to "Brown bread", "dal dhokli" to "Khaman dhokla", "shake" to "Mixed veg shaak", "vada pav" to "Medu vada",
)

class FoodTextTest {

    @Test
    fun sentences() {
        val failed = SENTENCES.mapNotNull { (said, want) ->
            val got = run(said)
            if (got == want) null else "\"$said\": wanted [$want] got [$got]"
        }
        println("sentences: ${SENTENCES.size - failed.size}/${SENTENCES.size}")
        assertTrue(failed.joinToString("\n"), failed.isEmpty())
    }

    @Test
    fun reviewedSentences() {
        fun check(cases: List<Pair<String, String>>, foods: List<FoodRef>) = cases.mapNotNull { (said, want) ->
            val got = run(said, foods)
            if (got == want) null else "\"$said\": wanted [$want] got [$got]"
        }
        val failed = check(REVIEWED, FOODS) + check(OWN_FIRST, MINE)
        println("reviewed: ${REVIEWED.size + OWN_FIRST.size - failed.size}/${REVIEWED.size + OWN_FIRST.size}")
        assertTrue(failed.joinToString("\n"), failed.isEmpty())
    }

    @Test
    fun mustNotMatch() {
        val failed = MUST_NOT.filter { (said, food) -> FoodText.parse(said, FOODS, NOON).items.any { it.food?.name == food } }
        assertEquals(emptyList<Pair<String, String>>(), failed)
    }

    @Test
    fun everyFoodIsFoundByItsNameAndPlural() {
        assertEquals(101, FOODS.size)
        val failed = mutableListOf<String>()
        for (food in FOODS) {
            val base = food.name.substringBefore(" (")
            val words = base.split(" ")
            // the plural goes on the thing, not on "nu shaak" or "with ghee"
            val head = if (" with " in base) 0 else words.lastIndex
            val plural = words.mapIndexed { i, w -> if (i == head && !w.endsWith("s")) w + "s" else w }.joinToString(" ")
            val pluralFull = food.name.replaceFirst(base, plural)
            for (said in listOf(food.name, pluralFull)) {
                val items = FoodText.parse(said, FOODS, NOON).items
                if (items.size != 1 || items[0].food?.id != food.id) failed += "$said -> ${items.map(::describe)}"
            }
        }
        assertEquals("", failed.joinToString("\n"))
    }

    @Test
    fun everyAliasReachesItsFood() {
        val failed = mutableListOf<String>()
        for (food in FOODS) {
            for (alias in food.aliases.split(" ").filter { it.isNotBlank() && it !in NOT_ALONE }) {
                val item = FoodText.parse(alias, FOODS, NOON).items.singleOrNull()
                val offered = listOfNotNull(item?.food) + item?.choices.orEmpty()
                // "roti", "sweet" and "dal" mean several foods: it is enough to be one tap away.
                if (food !in offered) failed += "${food.name}: $alias -> ${item?.let(::describe)}"
            }
        }
        assertEquals("", failed.joinToString("\n"))
    }

    @Test
    fun everyOwnAliasNamesARealFood() {
        val names = FOODS.map { it.name }.toSet()
        val used = FoodAliases.names.keys + FoodAliases.guesses.values.flatten()
        assertEquals(emptyList<String>(), used.filter { it !in names })
    }

    @Test
    fun useCountBreaksATieOnly() {
        val often = FOODS.map { if (it.name == "Margherita pizza" || it.name == "Dal makhani") it.copy(useCount = 9) else it }
        assertEquals("~Margherita pizza=1", run("pizza", often))
        assertEquals("$DAL=1", run("dal", often))
    }

    @Test
    fun choicesOfferTheOtherMatches() {
        val item = FoodText.parse("dal", FOODS, NOON).items.single()
        assertTrue(item.choices.map { it.name }.containsAll(listOf("Dal makhani", "Dal fry")))
        assertTrue(item.choices.size <= 4)
        assertTrue(item.choices.none { it.id == item.food?.id })
    }

    @Test
    fun heardIsHisOwnWords() {
        val items = FoodText.parse("3 Rotli, 2 Karela Fry", FOODS, NOON).items
        assertEquals(listOf("3 Rotli", "2 Karela Fry"), items.map { it.heard })
        assertEquals(2.0, items[1].servings, 0.0)
    }

    @Test
    fun aLoneAmountIsNotDropped() {
        assertEquals("?2 katori=2", run("2 katori"))
    }

    @Test
    fun nastoDependsOnTheClock() {
        assertEquals("BREAKFAST: Poha=1", run("nasto poha", now = LocalTime.of(8, 0)))
        assertEquals("SNACKS: Poha=1", run("nasto poha", now = LocalTime.of(17, 0)))
    }

    @Test
    fun customFoodsWork() {
        val mine = FOODS + FoodRef(500, "Banana milkshake with nuts", "shake, kela shake", "Mine", "glass", 350.0)
        assertEquals("Banana milkshake with nuts=1", run("banana milkshake with nuts", mine))
        assertEquals("Banana milkshake with nuts=2", run("2 glasses of kela shake", mine))
    }

    private companion object {
        /** Words of the alias string that only mean something with their neighbours. */
        val NOT_ALONE = setOf(
            "cottage", "cheese", "cumin", "moong", "rice", "masala", "sauce", "red", "white", "toor", "khatti", "mithi",
            "gourd", "bottle", "ivy", "whole", "kidney", "beans", "sev", "tomato", "mixed", "puffed", "cucumber",
            "kutchi", "bataka", "rava", "millet", "potato", "seed", "fry", "butter", "fried", "chinese", "pav", "bhaji",
            "shake", "garlic", "hung", "spinach", "scrambled",
        )
    }
}

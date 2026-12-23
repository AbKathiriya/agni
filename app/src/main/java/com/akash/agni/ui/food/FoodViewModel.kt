package com.akash.agni.ui.food

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.akash.agni.AppContainer
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.DayRecord
import com.akash.agni.data.Food
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.data.RecipeItem
import com.akash.agni.data.SavedMeal
import com.akash.agni.data.SavedMealItem
import com.akash.agni.domain.DayRules
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Today
import com.akash.agni.domain.food.Draft
import com.akash.agni.domain.food.DraftLine
import com.akash.agni.domain.food.Fix
import com.akash.agni.domain.food.FoodRef
import com.akash.agni.domain.food.FoodText
import com.akash.agni.domain.food.Ingredient
import com.akash.agni.domain.food.Recipes
import com.akash.agni.domain.food.TapGuard
import com.akash.agni.domain.food.mealAt
import com.akash.agni.domain.food.searchFoods
import com.akash.agni.health.HealthConnectManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Where logged food also goes (Health Connect). */
interface NutritionSync {
    suspend fun write(log: FoodLog)
    suspend fun delete(logId: Long)
}

private fun HealthConnectManager.asSync() = object : NutritionSync {
    override suspend fun write(log: FoodLog) {
        writeNutrition(log)
    }

    override suspend fun delete(logId: Long) = deleteNutrition(logId)
}

data class QuickItem(val food: Food, val servings: Double)
data class QuickMeal(val meal: SavedMeal, val items: List<QuickItem>) {
    val kcal get() = items.sumOf { it.food.kcal * it.servings }
}

/** The bar after an action; [canUndo] is false for a plain notice. */
data class UndoBar(val id: Int, val message: String, val canUndo: Boolean)

/** Everything the Food screen shows. Null numbers are not known yet and are left out. */
data class FoodState(
    val day: LocalDate,
    val today: LocalDate,
    val target: Int? = null,
    val proteinGoal: Int? = null,
    val bank: Int? = null,
    val treatName: String = "",
    val treatKcal: Int = 0,
    val logs: List<FoodLog> = emptyList(),
    /** The day before [day], to copy a meal from. */
    val dayBefore: List<FoodLog> = emptyList(),
    val foods: List<Food> = emptyList(),
    val quick: List<QuickMeal> = emptyList(),
    val recipes: Map<Long, List<RecipeItem>> = emptyMap(),
    /** The confirm list for what he typed or said; empty while he searches. */
    val draft: List<DraftLine> = emptyList(),
    val draftMeal: Meal = Meal.LUNCH,
    /** Search results for one typed food; null when not searching. */
    val matches: List<Food>? = null,
    val searchTerm: String = "",
    /** The meal he tapped "Add" on, if any. */
    val addingTo: Meal? = null,
    /** The meal that fits the time now. */
    val mealNow: Meal = Meal.LUNCH,
    val undo: UndoBar? = null,
) {
    val isToday get() = day == today
    val eaten get() = logs.sumOf { it.kcal }
    val protein get() = logs.sumOf { it.protein }
}

/** What the screen can ask for. Defaults do nothing, so a screenshot needs none of them. */
interface FoodActions {
    fun setText(text: String) {}
    fun shiftDay(days: Long) {}
    fun backToToday() {}
    fun addTo(meal: Meal?) {}
    fun fix(key: String, fix: Fix) {}
    fun setDraftMeal(meal: Meal) {}
    fun addDraft() {}
    fun link(line: DraftLine, food: Food) {}
    fun createFor(line: DraftLine, food: Food) {}
    fun add(food: Food, meal: Meal, servings: Double) {}
    fun change(log: FoodLog, servings: Double, meal: Meal) {}
    fun remove(log: FoodLog) {}
    fun logQuick(mealId: Long) {}
    fun copyMeal(meal: Meal) {}
    fun undo() {}
    fun dismissUndo() {}
    /** [id] 0 makes a new quick meal. Items are kept in the given order. */
    fun saveQuick(id: Long, name: String, meal: Meal, items: List<Pair<Long, Double>>) {}
    fun deleteQuick(meal: SavedMeal) {}
    /** [food] with id 0 is new; [then] gets it with its id. */
    fun saveFood(food: Food, then: (Food) -> Unit = {}) {}
    fun deleteFood(food: Food) {}
    fun saveRecipe(foodId: Long, name: String, makes: Double, items: List<Ingredient>) {}
}

private data class Input(
    val text: String = "",
    val fixes: Map<String, Fix> = emptyMap(),
    val meal: Meal? = null,
    val addingTo: Meal? = null,
)

private class Stored(
    val foods: List<Food>,
    val quick: List<QuickMeal>,
    val recipes: Map<Long, List<RecipeItem>>,
    val records: List<DayRecord>,
    val snapshot: Snapshot?,
)

private class Logs(val day: LocalDate, val today: LocalDate, val logs: List<FoodLog>, val before: List<FoodLog>)

private val SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM")

private fun Food.ref() = FoodRef(id, name, aliases, category, unit, kcal, useCount, custom)

@OptIn(ExperimentalCoroutinesApi::class)
class FoodViewModel(
    private val db: AgniDatabase,
    private val today: Today,
    snapshot: Flow<Snapshot?>,
    private val sync: NutritionSync,
    private val time: () -> LocalTime = { LocalTime.now() },
    millis: () -> Long = { SystemClock.elapsedRealtime() },
    scope: CoroutineScope? = null,
) : ViewModel() {

    constructor(c: AppContainer) : this(c.db, c.today, c.engine.snapshot(), c.health.asSync())

    private val scope: CoroutineScope = scope ?: viewModelScope
    private val extras = db.foodExtras()
    private val guard = TapGuard(millis = millis)
    /** One write at a time, so an undo never overtakes the log it takes back. */
    private val lock = Mutex()

    /** A past day the user opened on purpose; null shows today and follows the date. */
    private val opened = MutableStateFlow<LocalDate?>(null)
    private val input = MutableStateFlow(Input())
    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text

    /** The screen open on top. Here, so that turning the phone keeps it and what is typed in it. */
    var panel by mutableStateOf<FoodPanel?>(null)

    private val bar = MutableStateFlow<UndoBar?>(null)
    private var takeBack: (suspend () -> Unit)? = null
    private var barId = 0

    private val days: Flow<Logs> = combine(opened, today.date) { picked, now -> DayRules.shownDay(picked, now) to now }
        .flatMapLatest { (day, now) ->
            val epoch = day.toEpochDay()
            combine(db.foodLogs().forDay(epoch), db.foodLogs().forDay(epoch - 1)) { logs, before -> Logs(day, now, logs, before) }
        }

    private val quick: Flow<List<QuickMeal>> =
        combine(db.savedMeals().all(), extras.quickItems(), extras.foods()) { meals, items, foods ->
            val byId = foods.associateBy { it.id }
            meals.map { m ->
                QuickMeal(m, items.filter { it.savedMealId == m.id }.mapNotNull { i -> byId[i.foodId]?.let { QuickItem(it, i.servings) } })
            }
        }

    private val stored: Flow<Stored> = combine(
        extras.foods(), quick, extras.recipeItems(), db.dayRecords().all(), snapshot,
    ) { foods, quickMeals, recipes, records, snap -> Stored(foods, quickMeals, recipes.groupBy { it.foodId }, records, snap) }

    val state: StateFlow<FoodState> = combine(days, stored, input, bar, ::build)
        .stateIn(this.scope, SharingStarted.WhileSubscribed(5_000), FoodState(today.date.value, today.date.value))

    private fun build(d: Logs, s: Stored, typed: Input, undo: UndoBar?): FoodState {
        val refs = s.foods.map { it.ref() }
        val byId = s.foods.associateBy { it.id }
        val parsed = FoodText.parse(typed.text, refs, time())
        val draft = if (Draft.shows(typed.text, parsed)) Draft.lines(parsed, refs, typed.fixes) else emptyList()
        val term = Draft.searchTerm(typed.text)
        val shownInDraft = draft.mapNotNull { it.food?.id }.toSet()
        val snap = s.snapshot
        val record = s.records.firstOrNull { it.day == d.day.toEpochDay() }.takeIf { d.day < d.today }
        val mealNow = Meal.valueOf(mealAt(time()).name)
        return FoodState(
            day = d.day,
            today = d.today,
            target = record?.target ?: snap?.target,
            proteinGoal = snap?.settings?.proteinTarget,
            // Only today can lean on the bank, and only once the snapshot is about today.
            bank = snap?.bank?.takeIf { snap.today == d.today && d.day == d.today },
            treatName = snap?.settings?.treatName.orEmpty(),
            treatKcal = snap?.settings?.treatKcal ?: 0,
            logs = d.logs,
            dayBefore = d.before,
            foods = s.foods,
            quick = s.quick,
            recipes = s.recipes,
            draft = draft,
            draftMeal = typed.meal ?: parsed.meal?.let { Meal.valueOf(it.name) } ?: typed.addingTo ?: mealNow,
            matches = term?.let { t -> searchFoods(t, refs).filter { it.id !in shownInDraft }.mapNotNull { byId[it.id] } },
            searchTerm = term.orEmpty(),
            addingTo = typed.addingTo,
            mealNow = mealNow,
            undo = undo,
        )
    }

    // ---- day and input ----

    /** The screen's view of this model. */
    fun actions(): FoodActions = object : FoodActions {
        override fun setText(text: String) = this@FoodViewModel.setText(text)
        override fun shiftDay(days: Long) = this@FoodViewModel.shiftDay(days)
        override fun backToToday() = this@FoodViewModel.backToToday()
        override fun addTo(meal: Meal?) = this@FoodViewModel.addTo(meal)
        override fun fix(key: String, fix: Fix) = this@FoodViewModel.fix(key, fix)
        override fun setDraftMeal(meal: Meal) = this@FoodViewModel.setDraftMeal(meal)
        override fun addDraft() { this@FoodViewModel.addDraft() }
        override fun link(line: DraftLine, food: Food) { this@FoodViewModel.link(line, food) }
        override fun createFor(line: DraftLine, food: Food) { this@FoodViewModel.createFor(line, food) }
        override fun add(food: Food, meal: Meal, servings: Double) { this@FoodViewModel.add(food, meal, servings) }
        override fun change(log: FoodLog, servings: Double, meal: Meal) { this@FoodViewModel.change(log, servings, meal) }
        override fun remove(log: FoodLog) { this@FoodViewModel.remove(log) }
        override fun logQuick(mealId: Long) { this@FoodViewModel.logQuick(mealId) }
        override fun copyMeal(meal: Meal) { this@FoodViewModel.copyMeal(meal) }
        override fun undo() { this@FoodViewModel.undo() }
        override fun dismissUndo() = this@FoodViewModel.dismissUndo()
        override fun saveQuick(id: Long, name: String, meal: Meal, items: List<Pair<Long, Double>>) {
            this@FoodViewModel.saveQuick(id, name, meal, items)
        }
        override fun deleteQuick(meal: SavedMeal) { this@FoodViewModel.deleteQuick(meal) }
        override fun saveFood(food: Food, then: (Food) -> Unit) { this@FoodViewModel.saveFood(food, then) }
        override fun deleteFood(food: Food) { this@FoodViewModel.deleteFood(food) }
        override fun saveRecipe(foodId: Long, name: String, makes: Double, items: List<Ingredient>) {
            this@FoodViewModel.saveRecipe(foodId, name, makes, items)
        }
    }

    fun setText(value: String) {
        _text.value = value
        // What he changed belongs to the text he changed it in.
        input.update { if (value.isBlank()) it.copy(text = value, fixes = emptyMap(), meal = null) else it.copy(text = value) }
    }

    fun shiftDay(days: Long) {
        opened.value = DayRules.openedAfterShift(opened.value, today.now(), days)
    }

    fun backToToday() {
        opened.value = null
    }

    fun addTo(meal: Meal?) = input.update { it.copy(addingTo = meal, meal = null) }

    fun fix(key: String, fix: Fix) = input.update {
        val old = it.fixes[key] ?: Fix()
        val next = Fix(fix.foodId ?: old.foodId, fix.servings ?: old.servings, fix.removed || old.removed)
        it.copy(fixes = it.fixes + (key to next))
    }

    fun setDraftMeal(meal: Meal) = input.update { it.copy(meal = meal) }

    /** The day a new log goes to. Reads the clock, so nothing lands on yesterday just after midnight. */
    private fun logDay(): LocalDate = DayRules.shownDay(opened.value, today.now())

    private fun on(day: LocalDate) = if (day == today.now()) "" else " on ${day.format(SHORT_DAY)}"

    // ---- logging, each with an undo ----

    private fun show(message: String, undo: (suspend () -> Unit)?) {
        takeBack = undo
        bar.value = UndoBar(++barId, message, undo != null)
    }

    /** A second tap that came too soon: nothing is added, and the undo for the first stays. */
    private fun ignoreRepeat() {
        bar.value = UndoBar(++barId, "That was added once already.", takeBack != null)
    }

    /** Inserts [logs] and offers to remove exactly those again. */
    private fun log(logs: List<FoodLog>, message: String): Job {
        val added: Deferred<List<FoodLog>> = scope.async {
            lock.withLock {
                logs.map { entry ->
                    val saved = entry.copy(id = db.foodLogs().insert(entry))
                    db.foods().bumpUse(saved.foodId)
                    sync.write(saved)
                    saved
                }
            }
        }
        show(message) {
            val rows = added.await()
            lock.withLock {
                rows.forEach {
                    extras.deleteLog(it.id)
                    extras.unbumpUse(it.foodId)
                    sync.delete(it.id)
                }
            }
        }
        return added
    }

    private fun entry(food: Food, day: LocalDate, meal: Meal, servings: Double) = FoodLog(
        day = day.toEpochDay(), meal = meal, foodId = food.id, name = food.name, unit = food.unit,
        servings = servings, kcalPer = food.kcal, proteinPer = food.protein, carbsPer = food.carbs, fatPer = food.fat,
    )

    fun add(food: Food, meal: Meal, servings: Double): Job? {
        val day = logDay()
        if (!guard.first("food:$day:${food.id}:$meal:$servings")) return null.also { ignoreRepeat() }
        setText("")
        addTo(null)
        return log(listOf(entry(food, day, meal, servings)), "Added ${food.name}${on(day)}.")
    }

    /** Logs every line of the confirm list that has a food; the others stay in the field. */
    fun addDraft(): Job? {
        val now = state.value
        val ready = now.draft.filter { it.food != null }
        val day = logDay()
        val key = "list:$day"
        if (ready.isEmpty()) return null.also { if (guard.recent(key)) ignoreRepeat() }
        if (!guard.first(key)) return null.also { ignoreRepeat() }
        val byId = now.foods.associateBy { it.id }
        val logs = ready.mapNotNull { line -> byId[line.food?.id]?.let { entry(it, day, now.draftMeal, line.servings) } }
        val rest = now.draft.filter { it.food == null }.joinToString(", ") { it.heard }
        setText("")
        setText(rest)
        addTo(null)
        val what = if (logs.size == 1) logs.single().name else "${logs.size} foods"
        return log(logs, "Added $what${on(day)}.")
    }

    fun logQuick(mealId: Long): Job? {
        val day = logDay()
        val meal = state.value.quick.firstOrNull { it.meal.id == mealId } ?: return null
        if (meal.items.isEmpty()) return null
        if (!guard.first("quick:$day:$mealId")) return null.also { ignoreRepeat() }
        return log(meal.items.map { entry(it.food, day, meal.meal.meal, it.servings) }, "Added ${meal.meal.name}${on(day)}.")
    }

    /** Copies the same meal of the day before, with the values it was logged with. */
    fun copyMeal(meal: Meal): Job? {
        val day = logDay()
        val from = state.value.dayBefore.filter { it.meal == meal && it.day == day.toEpochDay() - 1 }
        if (from.isEmpty()) return null
        if (!guard.first("copy:$day:$meal")) return null.also { ignoreRepeat() }
        val now = System.currentTimeMillis()
        return log(
            from.map { it.copy(id = 0, day = day.toEpochDay(), loggedAt = now) },
            "Copied ${meal.label.lowercase()}${on(day)}.",
        )
    }

    fun change(log: FoodLog, servings: Double, meal: Meal) = scope.launch {
        lock.withLock {
            val updated = log.copy(servings = servings, meal = meal)
            db.foodLogs().update(updated)
            sync.write(updated) // same client id, newer version: replaces the old record
        }
    }

    fun remove(log: FoodLog): Job {
        val removed = scope.launch {
            lock.withLock {
                db.foodLogs().delete(log)
                sync.delete(log.id)
            }
        }
        show("Removed ${log.name}.") {
            removed.join()
            lock.withLock {
                db.foodLogs().insert(log)
                sync.write(log)
            }
        }
        return removed
    }

    fun undo(): Job? {
        val action = takeBack ?: return null
        takeBack = null
        bar.value = null
        guard.reset()
        return scope.launch { action() }
    }

    fun dismissUndo() {
        takeBack = null
        bar.value = null
    }

    // ---- quick meals, foods, recipes ----

    fun saveQuick(id: Long, name: String, meal: Meal, items: List<Pair<Long, Double>>) = scope.launch {
        if (items.isEmpty()) return@launch
        // One transaction, so a meal is never left with its name changed and its items gone.
        lock.withLock { db.withTransaction {
            val mealId = if (id == 0L) db.savedMeals().insert(SavedMeal(name = name, meal = meal))
            else id.also { extras.update(SavedMeal(id, name, meal)) }
            db.savedMeals().deleteItems(mealId)
            db.savedMeals().insertItems(items.map { SavedMealItem(savedMealId = mealId, foodId = it.first, servings = it.second) })
        } }
    }

    fun deleteQuick(meal: SavedMeal) = scope.launch {
        db.withTransaction {
            db.savedMeals().deleteItems(meal.id)
            db.savedMeals().delete(meal.id)
        }
    }

    /** Changes apply to future logging. Meals already logged keep the values they were logged with. */
    fun saveFood(food: Food, then: (Food) -> Unit = {}) = scope.launch {
        if (food.id == 0L) then(food.copy(id = db.foods().insert(food))) else {
            db.foods().update(food)
            then(food)
        }
    }

    /** Past logs are kept (they store their own copy); the food leaves search and any quick meals. */
    fun deleteFood(food: Food) = scope.launch {
        db.withTransaction {
            db.foods().delete(food)
            db.savedMeals().deleteItemsForFood(food.id)
            db.savedMeals().deleteEmptyMeals()
            extras.deleteRecipe(food.id)
        }
    }

    /** Puts [food] on a line he could not be understood on, and remembers the word for next time. */
    fun link(line: DraftLine, food: Food): Job {
        fix(line.key, Fix(foodId = food.id))
        return scope.launch {
            val word = Draft.foodPhrase(line.heard)
            val current = db.foods().byId(food.id) ?: return@launch
            if (word.isNotEmpty()) db.foods().update(current.copy(aliases = Draft.withAlias(current.aliases, word)))
        }
    }

    /** A new food made from a line of the list takes that line. */
    fun createFor(line: DraftLine, food: Food): Job = scope.launch {
        val word = Draft.foodPhrase(line.heard)
        val aliases = if (word.isEmpty() || word.equals(food.name, ignoreCase = true)) "" else "$word,"
        val id = db.foods().insert(food.copy(aliases = aliases))
        fix(line.key, Fix(foodId = id))
    }

    /**
     * Writes one katori of the pot as a custom food and keeps the ingredients. Food logs hold their own
     * numbers, so editing a recipe never changes a day already logged.
     */
    fun saveRecipe(foodId: Long, name: String, makes: Double, items: List<Ingredient>) = scope.launch {
        val per = Recipes.perKatori(items, makes) ?: return@launch
        lock.withLock { db.withTransaction {
            val old = if (foodId == 0L) null else db.foods().byId(foodId)
            val food = (old ?: Food(name = name, category = "My foods", unit = "katori", kcal = 0.0, protein = 0.0, carbs = 0.0, fat = 0.0, custom = true))
                .copy(name = name, unit = "katori", kcal = per.kcal, protein = per.protein, carbs = per.carbs, fat = per.fat)
            val id = if (old == null) db.foods().insert(food) else foodId.also { db.foods().update(food) }
            extras.deleteRecipe(id)
            extras.insertRecipe(
                items.map {
                    RecipeItem(
                        foodId = id, name = it.name, amount = it.amount, unit = it.unit, makes = makes,
                        kcal = it.total.kcal, protein = it.total.protein, carbs = it.total.carbs, fat = it.total.fat,
                    )
                }
            )
        } }
    }
}

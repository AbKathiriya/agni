package com.akash.agni.ui.food

import android.app.Application
import com.akash.agni.TestDb
import com.akash.agni.data.Food
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.domain.Today
import com.akash.agni.domain.food.Fix
import com.akash.agni.domain.food.RawFoods
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FoodViewModelTest {

    @get:Rule
    val t = TestDb()

    private val start = LocalDate.of(2026, 12, 22)
    private var date = start
    private var time = LocalTime.of(13, 0)
    private var millis = 100_000L
    private val health = mutableSetOf<Long>()
    private val scope = CoroutineScope(Dispatchers.Unconfined + Job())
    private lateinit var vm: FoodViewModel

    private var rotli = 0L
    private var dal = 0L
    private var chai = 0L

    @Before
    fun open() = runBlocking {
        rotli = food("Rotli (plain)", "piece", 70.0)
        dal = food("Gujarati dal", "katori", 140.0)
        chai = food("Masala chai", "cup", 120.0)
        val sync = object : NutritionSync {
            override suspend fun write(log: FoodLog) {
                health += log.id
            }

            override suspend fun delete(logId: Long) {
                health -= logId
            }
        }
        vm = FoodViewModel(t.db, Today { date }, flowOf(null), sync, { time }, { millis }, scope)
        scope.launch { vm.state.collect {} }
        await { it.foods.size == 3 }
        Unit
    }

    @After
    fun close() = scope.cancel()

    private suspend fun food(name: String, unit: String, kcal: Double) =
        t.db.foods().insert(Food(name = name, category = "Gujarati", unit = unit, kcal = kcal, protein = 3.0, carbs = 10.0, fat = 1.0))

    private suspend fun await(test: (FoodState) -> Boolean): FoodState = withTimeout(10_000) { vm.state.first(test) }

    private suspend fun logs(day: LocalDate = date) = t.db.foodLogs().forRangeOnce(day.toEpochDay(), day.toEpochDay())

    private suspend fun byId(id: Long) = t.db.foods().byId(id)!!

    /** A log that was there before; undo must leave it. */
    private suspend fun older(day: LocalDate = date, meal: Meal = Meal.BREAKFAST) = t.db.foodLogs().insert(
        FoodLog(day = day.toEpochDay(), meal = meal, foodId = chai, name = "Masala chai", unit = "cup", servings = 1.0, kcalPer = 120.0, proteinPer = 3.0, carbsPer = 10.0, fatPer = 1.0),
    )

    @Test
    fun aSingleFoodCanBeUndone() = runBlocking {
        val before = older()
        vm.add(byId(rotli), Meal.LUNCH, 3.0)!!.join()
        assertEquals(2, logs().size)
        assertEquals(1, byId(rotli).useCount)
        assertEquals("Added Rotli (plain).", await { it.undo != null }.undo!!.message)
        vm.undo()!!.join()
        assertEquals(listOf(before), logs().map { it.id })
        assertEquals(0, byId(rotli).useCount)
        assertTrue(health.isEmpty())
    }

    @Test
    fun theTextListAddsEveryKnownFoodAndUndoRemovesThoseOnly() = runBlocking {
        val before = older()
        vm.setText("3 rotli, dal, chai")
        await { it.draft.size == 3 }
        vm.addDraft()!!.join()
        assertEquals(4, logs().size)
        assertEquals(3.0, logs().first { it.foodId == rotli }.servings, 1e-9)
        assertTrue("guessed from the time", logs().filter { it.id != before }.all { it.meal == Meal.LUNCH })
        assertEquals("", vm.text.value)
        vm.undo()!!.join()
        assertEquals(listOf(before), logs().map { it.id })
    }

    @Test
    fun whatIsNotKnownStaysInTheField() = runBlocking {
        vm.setText("2 rotli, 1 gathiya")
        await { it.draft.size == 2 }
        vm.addDraft()!!.join()
        assertEquals(listOf(rotli), logs().map { it.foodId })
        assertEquals("1 gathiya", vm.text.value)
    }

    @Test
    fun aQuickMealCanBeUndone() = runBlocking {
        val before = older()
        vm.saveQuick(0, "Usual lunch", Meal.LUNCH, listOf(rotli to 3.0, dal to 1.0)).join()
        val id = await { it.quick.singleOrNull()?.items?.size == 2 }.quick.single().meal.id
        vm.logQuick(id)!!.join()
        assertEquals(3, logs().size)
        vm.undo()!!.join()
        assertEquals(listOf(before), logs().map { it.id })
    }

    @Test
    fun aDoubleTapLogsOnceAndSaysSo() = runBlocking {
        vm.saveQuick(0, "Usual lunch", Meal.LUNCH, listOf(rotli to 3.0)).join()
        val id = await { it.quick.singleOrNull()?.items?.size == 1 }.quick.single().meal.id
        vm.logQuick(id)!!.join()
        millis += 1_000
        assertNull(vm.logQuick(id))
        assertEquals(1, logs().size)
        val bar = await { it.undo?.message == "That was added once already." }.undo!!
        assertTrue(bar.canUndo)
        // Undo of the notice still removes the first one, and the tap is wanted again.
        vm.undo()!!.join()
        assertTrue(logs().isEmpty())
        vm.logQuick(id)!!.join()
        millis += 1_500
        vm.logQuick(id)!!.join()
        assertEquals(2, logs().size)
    }

    @Test
    fun aSecondTapOnAddFoodOrAddListIsIgnored() = runBlocking {
        val r = byId(rotli)
        vm.add(r, Meal.LUNCH, 1.0)!!.join()
        assertNull(vm.add(r, Meal.LUNCH, 1.0))
        vm.setText("dal")
        await { it.draft.size == 1 }
        vm.addDraft()!!.join()
        assertNull(vm.addDraft())
        assertEquals(2, logs().size)
    }

    @Test
    fun yesterdaysMealCanBeCopiedAndUndone() = runBlocking {
        older(start.minusDays(1), Meal.LUNCH)
        older(start.minusDays(1), Meal.DINNER)
        await { it.dayBefore.size == 2 }
        vm.copyMeal(Meal.LUNCH)!!.join()
        assertEquals(listOf(Meal.LUNCH), logs().map { it.meal })
        assertNull(vm.copyMeal(Meal.LUNCH))
        vm.undo()!!.join()
        assertTrue(logs().isEmpty())
        assertEquals(2, logs(start.minusDays(1)).size)
    }

    @Test
    fun aDeletedLogCanBeBroughtBack() = runBlocking {
        older()
        val log = await { it.logs.size == 1 }.logs.single()
        vm.remove(log).join()
        assertTrue(logs().isEmpty())
        vm.undo()!!.join()
        assertEquals(listOf(log), logs())
    }

    @Test
    fun theShownDayFollowsMidnightAndSoDoesALog() = runBlocking {
        date = start.plusDays(1)
        // Logged before anything noticed the new day: it still goes to the new day.
        vm.add(byId(rotli), Meal.BREAKFAST, 1.0)!!.join()
        assertEquals(1, logs(start.plusDays(1)).size)
        assertTrue(logs(start).isEmpty())
        assertEquals(start.plusDays(1), await { it.day == date && it.logs.size == 1 }.day)
    }

    @Test
    fun aPastDayStaysOpenOverMidnightAndSaysWhereLogsGo() = runBlocking {
        vm.shiftDay(-1)
        date = start.plusDays(1)
        vm.add(byId(rotli), Meal.DINNER, 1.0)!!.join()
        assertEquals(1, logs(start.minusDays(1)).size)
        assertTrue(await { it.undo != null }.undo!!.message.startsWith("Added Rotli (plain) on "))
        assertEquals(start.minusDays(1), await { it.today == date }.day)
        vm.backToToday()
        assertEquals(start.plusDays(1), await { it.isToday }.day)
    }

    @Test
    fun theMealComesFromTheWordsThenTheButtonThenTheTime() = runBlocking {
        time = LocalTime.of(8, 0)
        vm.setText("dal")
        assertEquals(Meal.BREAKFAST, await { it.draft.size == 1 }.draftMeal)
        vm.addTo(Meal.SNACKS)
        assertEquals(Meal.SNACKS, await { it.addingTo != null }.draftMeal)
        vm.setText("dinner dal")
        assertEquals(Meal.DINNER, await { it.draft.size == 1 && it.draftMeal != Meal.SNACKS }.draftMeal)
        vm.setDraftMeal(Meal.LUNCH)
        assertEquals(Meal.LUNCH, await { it.draftMeal == Meal.LUNCH }.draftMeal)
    }

    @Test
    fun aChangedAmountIsWhatGetsLogged() = runBlocking {
        vm.setText("rotli")
        val line = await { it.draft.size == 1 }.draft.single()
        vm.fix(line.key, Fix(servings = 2.5))
        await { it.draft.single().servings == 2.5 }
        vm.addDraft()!!.join()
        assertEquals(2.5, logs().single().servings, 1e-9)
    }

    @Test
    fun linkingAnUnknownWordIsRemembered() = runBlocking {
        vm.setText("2 varan")
        val line = await { it.draft.singleOrNull()?.food == null && it.draft.size == 1 }.draft.single()
        vm.link(line, byId(dal)).join()
        await { it.draft.singleOrNull()?.food?.id == dal }
        vm.setText("")
        vm.setText("varan")
        assertEquals(dal, await { it.draft.singleOrNull()?.food != null }.draft.single().food!!.id)
    }

    @Test
    fun aNewFoodFromAnUnknownWordTakesItsLine() = runBlocking {
        vm.setText("2 gathiya")
        val line = await { it.draft.size == 1 }.draft.single()
        vm.createFor(line, Food(name = "Gathiya", category = "My foods", unit = "30 g", kcal = 160.0, protein = 4.0, carbs = 12.0, fat = 10.0, custom = true)).join()
        val filled = await { it.draft.singleOrNull()?.food != null }.draft.single()
        assertEquals("Gathiya", filled.food!!.name)
        assertEquals(2.0, filled.servings, 1e-9)
    }

    @Test
    fun editingARecipeNeverChangesPastLogs() = runBlocking {
        val bhindi = RawFoods.all.first { it.name == "Bhindi" }
        val oil = RawFoods.all.first { it.name == "Oil" }
        vm.saveRecipe(0, "My bhindi", 4.0, listOf(bhindi.ingredient(500.0, "g"), oil.ingredient(2.0, "tbsp"))).join()
        val state = await { s -> s.foods.any { it.name == "My bhindi" } && s.recipes.isNotEmpty() }
        val made = state.foods.first { it.name == "My bhindi" }
        assertEquals(103.0, made.kcal, 1e-9)
        assertEquals("katori", made.unit)
        assertTrue(made.custom)
        assertEquals(2, state.recipes.getValue(made.id).size)
        vm.add(made, Meal.LUNCH, 1.0)!!.join()

        vm.saveRecipe(made.id, "My bhindi", 2.0, listOf(bhindi.ingredient(500.0, "g"))).join()
        assertEquals(83.0, byId(made.id).kcal, 1e-9)
        assertEquals("used once, still", 1, byId(made.id).useCount)
        assertEquals(103.0, logs().single().kcalPer, 1e-9)
        assertEquals(1, await { it.recipes[made.id]?.size == 1 }.recipes.getValue(made.id).size)

        vm.deleteFood(byId(made.id)).join()
        assertTrue(await { it.recipes.isEmpty() }.recipes.isEmpty())
        assertEquals(1, logs().size)
    }

    @Test
    fun quickMealsKeepTheOrderTheyWereSavedInAndLoseDeletedFoods() = runBlocking {
        vm.saveQuick(0, "Lunch", Meal.LUNCH, listOf(dal to 1.0, rotli to 3.0)).join()
        val saved = await { it.quick.singleOrNull()?.items?.size == 2 }.quick.single()
        vm.saveQuick(saved.meal.id, "My lunch", Meal.DINNER, listOf(rotli to 2.0, dal to 1.0)).join()
        // The name and the items arrive from two queries, so wait for both.
        val edited = await { s ->
            s.quick.singleOrNull()?.let { q -> q.meal.name == "My lunch" && q.items.map { it.food.id } == listOf(rotli, dal) } == true
        }.quick.single()
        assertEquals(Meal.DINNER, edited.meal.meal)
        vm.deleteFood(byId(rotli)).join()
        assertEquals(listOf(dal), await { it.quick.single().items.size == 1 }.quick.single().items.map { it.food.id })
        vm.deleteQuick(edited.meal).join()
        assertTrue(await { it.quick.isEmpty() }.quick.isEmpty())
    }
}

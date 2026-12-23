package com.akash.agni.ui.food

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.data.DayKind
import com.akash.agni.data.Food
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.data.RecipeItem
import com.akash.agni.data.SavedMeal
import com.akash.agni.domain.food.DraftLine
import com.akash.agni.domain.food.FoodRef
import com.akash.agni.ui.poster.LocalReducedMotion
import com.akash.agni.ui.poster.PosterNavBar
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Baselines of the Food screen; compare with design/ref/Food.png. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class FoodScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 23)

    private fun food(id: Long, name: String, unit: String, kcal: Double, use: Int = 0, custom: Boolean = false) =
        Food(id, name, "", "Gujarati", unit, kcal, 3.0, 12.0, 3.0, custom, use)

    private val rotli = food(1, "Rotli (plain)", "piece", 70.0, use = 30)
    private val dal = food(2, "Gujarati dal", "katori", 140.0, use = 20)
    private val chai = food(3, "Masala chai", "cup", 120.0, use = 12)
    private val paneer = food(4, "Paneer bhurji", "katori", 280.0)
    private val long = food(5, "Dudhi chana dal nu shaak", "katori", 130.0, use = 2)
    private val mine = food(6, "My Sunday undhiyu with extra muthiya", "katori", 260.0, custom = true)
    private val foods = listOf(rotli, dal, chai, long, paneer, mine)

    private fun log(id: Long, meal: Meal, f: Food, servings: Double, day: LocalDate = today) = FoodLog(
        id, day.toEpochDay(), meal, f.id, f.name, f.unit, servings, f.kcal, f.protein * 4, f.carbs, f.fat, 0,
    )

    private val quick = listOf(
        QuickMeal(SavedMeal(1, "Usual lunch", Meal.LUNCH), listOf(QuickItem(rotli, 3.0), QuickItem(dal, 1.0))),
        QuickMeal(SavedMeal(2, "Thepla and dahi", Meal.BREAKFAST), listOf(QuickItem(long, 2.0))),
    )

    private val day = FoodState(
        day = today, today = today, target = 1530, proteinGoal = 100, bank = 260, treatName = "Saturday thali", treatKcal = 400,
        logs = listOf(log(1, Meal.BREAKFAST, chai, 1.0), log(2, Meal.LUNCH, rotli, 3.0), log(3, Meal.LUNCH, long, 1.5), log(4, Meal.SNACKS, paneer, 2.0)),
        dayBefore = listOf(log(9, Meal.DINNER, dal, 1.0, today.minusDays(1))),
        foods = foods, quick = quick,
    )

    private val empty = FoodState(day = today, today = today, target = 1530, proteinGoal = 100, bank = 0, treatName = "Saturday thali", treatKcal = 400, foods = foods, quick = quick)

    private fun ref(f: Food) = FoodRef(f.id, f.name, "", f.category, f.unit, f.kcal, f.useCount)

    private val listed = empty.copy(
        logs = day.logs,
        draft = listOf(
            DraftLine("a", "3 rotli", ref(rotli), 3.0, sure = true),
            DraftLine("b", "paneer", ref(paneer), 1.0, listOf(ref(long), ref(dal))),
            DraftLine("c", "2 gathiya", null, 2.0),
        ),
    )

    private fun shoot(
        name: String,
        state: FoodState,
        text: String = "",
        dark: Boolean = false,
        fontScale: Float = 1f,
        panel: FoodPanel? = null,
        keyboardHeight: Int? = null,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalReducedMotion provides true, LocalDensity provides Density(density.density, fontScale)) {
                PosterTheme(DayKind.REST, dark) {
                    // A short box stands for the room that is left above the keyboard.
                    Box(if (keyboardHeight == null) Modifier else Modifier.height(keyboardHeight.dp)) {
                        FoodContent(
                            state, text, object : FoodActions {}, keyboardUp = keyboardHeight != null, panel = panel,
                            bottomBar = { PosterNavBar(PosterTab.FOOD, {}) },
                        )
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun day() = shoot("food_day", day)

    @Test fun dayDark() = shoot("food_day_dark", day, dark = true)

    @Test fun emptyDay() = shoot("food_empty", empty)

    @Test fun loading() = shoot("food_loading", FoodState(today, today))

    @Test fun overCovered() = shoot("food_over_covered", day.copy(target = 800, bank = 600, undo = UndoBar(1, "Added 3 foods.", true)))

    @Test fun overNotCovered() = shoot("food_over", day.copy(target = 800, bank = 20))

    @Test fun pastDay() = shoot("food_past", day.copy(day = today.minusDays(6), bank = null))

    @Test fun pastDayDark() = shoot("food_past_dark", day.copy(day = today.minusDays(6), bank = null), dark = true)

    @Test fun confirmList() = shoot("food_confirm", listed, "3 rotli, paneer, 2 gathiya")

    @Test fun confirmListDark() = shoot("food_confirm_dark", listed, "3 rotli, paneer, 2 gathiya", dark = true)

    @Test fun search() = shoot("food_search", empty.copy(matches = listOf(dal, mine, long), searchTerm = "da"), "da")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun dayLargeFont() = shoot("food_day_large_font", day.copy(target = 12_530), fontScale = 1.5f)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun confirmAboveKeyboard() = shoot("food_confirm_keyboard", listed, "3 rotli, paneer, 2 gathiya", fontScale = 1.5f, keyboardHeight = 460)

    @Test fun newFood() = shoot("food_new", empty, panel = FoodPanel.NewFood("Gathiya"))

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun quickEditor() = shoot(
        "food_quick_editor", empty, fontScale = 1.5f,
        panel = FoodPanel.Quick(1, "Usual lunch", Meal.LUNCH, listOf(1L to 3.0, 5L to 1.0)),
    )

    @Test
    fun recipe() = shoot(
        "food_recipe",
        empty.copy(
            recipes = mapOf(
                6L to listOf(
                    RecipeItem(1, 6, "Bhindi", 500.0, "g", 165.0, 9.5, 37.5, 1.0, 4.0),
                    RecipeItem(2, 6, "Oil", 2.0, "tbsp", 248.0, 0.0, 0.0, 28.0, 4.0),
                ),
            ),
        ),
        panel = FoodPanel.Recipe(mine),
    )
}

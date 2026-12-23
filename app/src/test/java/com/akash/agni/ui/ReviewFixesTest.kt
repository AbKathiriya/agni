package com.akash.agni.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.akash.agni.data.DayKind
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.ui.food.FoodActions
import com.akash.agni.ui.food.FoodPanel
import com.akash.agni.ui.food.FoodPanelView
import com.akash.agni.ui.food.FoodState
import com.akash.agni.ui.food.LogRow
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.settings.NumberKind
import com.akash.agni.ui.settings.SettingNumber
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class ReviewFixesTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun swipingAnEditedEntryRemovesItsCurrentAmount() {
        var log by mutableStateOf(
            FoodLog(id = 1, day = 0, meal = Meal.LUNCH, foodId = 1, name = "Gujarati dal", unit = "katori", servings = 1.0, kcalPer = 140.0, proteinPer = 3.0, carbsPer = 10.0, fatPer = 1.0),
        )
        val removed = mutableListOf<Double>()
        val actions = object : FoodActions {
            override fun remove(log: FoodLog) {
                removed += log.servings
            }
        }
        compose.setContent { PosterTheme(DayKind.REST, false) { LogRow(log, actions) {} } }
        compose.waitForIdle()
        log = log.copy(servings = 3.0)
        compose.onNodeWithText("Gujarati dal", substring = true).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        // Material may confirm a swipe more than once; removing is safe to repeat, the amount is what counts.
        assertEquals(setOf(3.0), removed.toSet())
    }

    @Test
    fun aHalfTypedRecipeOutlivesTheScreen() {
        // The panel is held outside the screen, as the view model holds it over a rotation.
        val panel = FoodPanel.Recipe()
        var shown by mutableStateOf(true)
        compose.setContent {
            PosterTheme(DayKind.REST, false) { if (shown) FoodPanelView(panel, FoodState(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 23)), object : FoodActions {}) {} }
        }
        compose.onNodeWithText("Name, for example my bhindi shaak").performTextInput("My shaak")
        compose.onNodeWithText("How many katoris does the pot make?").performTextInput("4")
        shown = false
        compose.waitForIdle()
        shown = true

        compose.onNodeWithText("My shaak").assertIsDisplayed()
        compose.onNodeWithText("4").assertIsDisplayed()
    }

    @Test
    fun aCorrectedNumberShowsWhatWasSaved() {
        compose.setContent {
            PosterTheme(DayKind.REST, false) {
                // As with a calorie target under the floor: what is saved stays 1500.
                SettingNumber("Calories a day", "1500", NumberKind.TARGET_KCAL, { _, _ -> }, note = "Never below 1500.")
            }
        }
        compose.onNodeWithText("1500").performTextReplacement("1000")
        compose.onNodeWithText("1000").performImeAction()

        compose.onNodeWithText("1500").assertIsDisplayed()
        compose.onNodeWithText("Never below 1500.").assertIsDisplayed()
    }
}

package com.akash.agni.wear.ui

import android.app.Application
import com.akash.agni.wear.workout.Summary
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performRotaryScrollInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.wear.workout.WorkoutUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The buttons and the bezel of the set screen reach the workout. */
@RunWith(AndroidJUnit4::class)
// Real text sizes and shapes, so that a click lands where it would on the watch.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-small-notlong-round-watch-340dpi", application = Application::class)
class WatchPlayerTest {

    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = object : PlayerActions {
        override fun done() { calls += "done" }
        override fun reps(by: Int) { calls += "reps $by" }
        override fun weight(steps: Int) { calls += "weight $steps" }
        override fun discard() { calls += "discard" }
        override fun skipRest() { calls += "skip" }
    }

    private fun showSet() {
        val start = SessionEngine.start(Plan.lowerCore, "lower_core", 0L) { SetStart(weightKg = 10.0, warmupWeightKg = 10.0) }
        val s = SessionEngine.skipExercise(start, 1_000)
        compose.setContent {
            AgniWearTheme(dayKindOf(s.planValue)) {
                PlayerContent(WorkoutUi(s, WeightUnit.KG, emptyMap()), 2_000, actions)
            }
        }
    }

    @Test
    fun setDoneLogsTheSet() {
        showSet()
        compose.onNodeWithText("Set done").performClick()
        assertEquals(listOf("done"), calls)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theBezelChangesTheReps() {
        showSet()
        compose.onNode(isFocused()).performRotaryScrollInput { rotateToScrollVertically(140f) }
        assertEquals(listOf("reps 1"), calls)
    }

    @Test
    fun aTapOnTheWeightOpensItAndTheButtonsChangeIt() {
        showSet()
        compose.onNodeWithText("reps · 10 kg").performClick()
        compose.onNodeWithContentDescription("More weight").performClick()
        assertEquals(listOf("weight 1"), calls)
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    private fun lowerCore() = SessionEngine.skipExercise(
        SessionEngine.start(Plan.lowerCore, "lower_core", 0L) { SetStart(weightKg = 10.0, warmupWeightKg = 10.0) }, 1_000,
    )

    @Test
    fun discardNeedsASecondTap() {
        compose.setContent { PlayerContent(WorkoutUi(lowerCore(), WeightUnit.KG, emptyMap()), 2_000, actions, Overlay.END) }
        tap("Discard")
        assertEquals(emptyList<String>(), calls)
        tap("Tap again to discard")
        assertEquals(listOf("discard"), calls)
    }

    @Test
    fun aDiscardedWorkoutLeavesTheConfirmScreen() {
        // As the service leaves it: a summary, and the phase still in a set.
        val summary = Summary(1, 0, null, null, null, completed = false, discarded = true, kept = false)
        val ui = WorkoutUi(lowerCore(), WeightUnit.KG, emptyMap(), summary = summary)
        compose.setContent { PlayerContent(ui, 2_000, actions, Overlay.END) }
        compose.onNodeWithText("Nothing saved").assertExists()
        compose.onNodeWithText("End workout?").assertDoesNotExist()
    }

    @Test
    fun aSecondTapOnTheNextScreenIsIgnored() {
        var time = 1_000L
        val set = lowerCore()
        var ui by mutableStateOf(WorkoutUi(set, WeightUnit.KG, emptyMap()))
        compose.setContent { PlayerContent(ui, 3_000, actions, uptime = { time }) }
        // The first set was done; the rest screen takes its place.
        ui = ui.copy(session = SessionEngine.completeSet(set, 2_000))
        compose.waitForIdle()
        time += 200
        tap("Skip")
        assertEquals(emptyList<String>(), calls)
        time += 400
        tap("Skip")
        assertEquals(listOf("skip"), calls)
    }
}

package com.akash.agni

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.domain.PainLog
import com.akash.agni.domain.SessionSaver
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.player.SessionStore
import com.akash.agni.ui.workout.PlayerViewModel
import com.akash.agni.workout.ActiveWorkout
import com.akash.agni.workout.WorkoutAlerts
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The player's own behaviour: when it teaches, when it holds a timer, what "it hurts" does. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class PlayerFlowTest {

    @get:Rule
    val t = TestDb()

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var clock = 0L
    private val pain by lazy { PainLog(t.db) }
    private lateinit var active: ActiveWorkout

    @Before
    fun setUp() {
        clock = millisAt(t.today.toEpochDay(), 10)
        val file = File(Files.createTempDirectory("agni-player").toFile(), "session.json")
        active = ActiveWorkout(
            SessionStore(file), t.db, flowOf(WeightUnit.LB), SessionSaver(t.db, HealthConnectManager(app), t.engine),
            WorkoutAlerts(app), scope, now = { clock },
        )
        runBlocking { active.awaitSave() }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()): PlayerViewModel {
        val vm = ViewModelProvider(
            ViewModelStore(),
            viewModelFactory {
                initializer {
                    PlayerViewModel(
                        active, t.db, saved, flowOf(WeightUnit.LB), { null }, "lower_core",
                        now = { clock }, pain = pain,
                    )
                }
            },
        )[PlayerViewModel::class.java]
        idleUntil { vm.state.value.session != null && vm.state.value.history != null }
        return vm
    }

    private fun idleUntil(done: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        throw AssertionError("never happened")
    }

    private val session get() = active.session.value!!

    /** Past the bike warm-up and the squat's warm-up set. */
    private fun toSquat() {
        active.completeSet()
        active.completeSet()
        active.skipRest()
    }

    @Test
    fun aNewExerciseIsExplainedFirstAndOnlyOnce() {
        val vm = viewModel()
        idleUntil { vm.state.value.learn }
        assertTrue(vm.state.value.learnAuto)
        vm.closeLearn()
        idleUntil { !vm.state.value.learn }
        vm.openLearn()
        idleUntil { vm.state.value.learn }
        assertFalse(vm.state.value.learnAuto)
    }

    @Test
    fun anExerciseYouDidThreeTimesStartsAtOnce() {
        for (day in 1..3) t.add(setLog("bike_warmup", t.daysAgo(day), 0, 0.0, sessionId = day.toLong()))
        val vm = viewModel()
        assertFalse(vm.state.value.learn)
    }

    @Test
    fun readingHoldsATimerButNeverEndsYourOwnPause() {
        val vm = viewModel()
        vm.hold()
        assertTrue(session.isPaused)
        vm.release()
        assertFalse(session.isPaused)

        vm.togglePause()
        vm.hold()
        vm.release()
        assertTrue(session.isPaused)
    }

    @Test
    fun pauseInTheMenuStaysAfterTheMenuCloses() {
        val vm = viewModel()
        vm.hold()
        vm.pauseFromMenu()
        vm.release()
        assertTrue(session.isPaused)
    }

    @Test
    fun aPauseTheAppMadeDoesNotOutliveTheProcess() {
        val saved = SavedStateHandle()
        viewModel(saved).hold()
        assertTrue(session.isPaused)
        // The process dies with the panel open: a new player starts from what was saved.
        viewModel(saved)
        assertFalse(session.isPaused)
    }

    @Test
    fun aHurtKneeIsReportedAndTheExerciseReplaced() {
        val vm = viewModel()
        toSquat()
        active.completeSet()
        active.skipRest()
        vm.reportPain("knee", "goblet_squat")
        vm.replaceForPain("glute_bridge", setOf("goblet_squat", "leg_press"))
        idleUntil { session.shownBlock.exerciseId == "glute_bridge" }
        // What you already did stays, and the exercises that hurt are not offered again.
        assertEquals(listOf("goblet_squat", "goblet_squat"), session.sets.filter { it.blockIndex == 1 }.map { it.exerciseId })
        assertTrue(session.shownBlock.swaps.none { it == "goblet_squat" || it == "leg_press" })
        assertEquals(setOf("knee"), runBlocking { pain.areas.first() })
        idleUntil { vm.state.value.pain == setOf("knee") }
    }

    @Test
    fun aBusyMachineKeepsTheWayBack() {
        val vm = viewModel()
        toSquat()
        vm.swap("leg_press")
        idleUntil { session.shownBlock.exerciseId == "leg_press" }
        assertEquals(listOf("goblet_squat"), session.shownBlock.swaps)
    }

    @Test
    fun theFinishedScreenComparesWithLastTime() {
        t.add(session(t.today.toEpochDay() - 7))
        t.add(setLog("goblet_squat", t.daysAgo(7), 8, WeightUnit.LB.toKg(20.0)))
        val vm = viewModel()
        toSquat()
        active.stepWeight(1)
        active.completeSet()
        vm.finish()
        idleUntil { vm.state.value.result != null }
        val result = vm.state.value.result!!
        assertEquals("Part\ndone.", result.title)
        assertTrue(result.text!!, result.text!!.contains("Goblet squat: 25 lb, up from 20 lb."))
        assertEquals(Plan.lowerCore.dayKind, result.kind)
    }

    @Test
    fun endingWithNothingDoneSaysSo() {
        val vm = viewModel()
        vm.finish()
        idleUntil { vm.state.value.nothing }
        assertTrue(vm.state.value.done)
    }
}

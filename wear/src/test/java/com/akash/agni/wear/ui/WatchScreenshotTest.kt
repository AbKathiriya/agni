package com.akash.agni.wear.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material3.AppScaffold
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.sync.ExerciseHint
import com.akash.agni.wear.workout.Summary
import com.akash.agni.wear.workout.WorkoutUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val T0 = 1_700_000_000_000L
private val LB = WeightUnit.LB

private fun start(workout: Workout, lb: Double = 40.0): Session =
    SessionEngine.start(workout, workout.id, T0) { SetStart(weightKg = LB.toKg(lb), warmupWeightKg = LB.toKg(lb / 2)) }

/** Skips to the block of this exercise. */
private fun Session.at(exerciseId: String): Session {
    var s = this
    while (s.shownBlock.exerciseId != exerciseId) s = SessionEngine.skipExercise(s, T0 + 1_000)
    return s
}

/** In the second real set, after a rest. */
private fun secondSet(s: Session): Session {
    var x = SessionEngine.completeSet(s, T0 + 60_000)
    x = SessionEngine.skipRest(x, T0 + 61_000)
    x = SessionEngine.completeSet(x, T0 + 120_000)
    return SessionEngine.skipRest(x, T0 + 121_000)
}

private fun ui(s: Session) = WorkoutUi(s, LB, emptyMap<String, ExerciseHint>(), heartRate = 128)

private val squats = secondSet(start(Plan.lowerCore).at("goblet_squat"))
private val resting = SessionEngine.completeSet(squats, T0 + 200_000)
private val longName = start(Plan.lowerCore, 100.0).at("split_squat").let {
    SessionEngine.swapExercise(it, "trx_split_squat", { SetStart(weightKg = LB.toKg(100.0)) }, T0 + 1_000)
}
private val plank = start(Plan.lowerCore).at("plank")
private val intervals = start(Plan.upperConditioning).at("bike_intervals")

/** Every screen of the watch on a round face, saved as a picture to look at. */
abstract class WatchScreenshots(private val size: String) {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, kind: DayKind = DayKind.LEGS, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                // Grey outside the circle: what is there is not on the watch.
                Box(Modifier.fillMaxSize().background(Color.Gray)) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(WatchColors.Night)) {
                        AgniWearTheme(kind) { AppScaffold(timeText = {}) { content() } }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$size.png")
    }

    private fun player(
        name: String,
        s: Session,
        now: Long = T0 + 201_000,
        overlay: Overlay = Overlay.NONE,
        fontScale: Float = 1f,
    ) = shoot(name, dayKindOf(s.planValue), fontScale) {
        PlayerContent(ui(s), now, object : PlayerActions {}, overlay)
    }

    private fun home(name: String, state: HomeState, fontScale: Float = 1f) =
        shoot(name, state.today?.kind ?: DayKind.REST, fontScale) { HomeContent(state, {}, {}) }

    private fun today(w: Workout) = HomeState(todayOf(w, w), others = Plan.all.filter { it.id != w.id })

    @Test fun homeLegs() = home("home_legs", today(Plan.lowerCore))
    @Test fun homeUpper() = home("home_upper", today(Plan.upperConditioning))
    @Test fun homeFull() = home("home_full", today(Plan.fullBody))
    @Test fun homeWalk() = home("home_walk", today(Plan.inclineWalk))
    @Test fun homeRestDay() = home("home_rest", HomeState(null, others = Plan.all, synced = false))
    @Test fun homeLargeFont() = home("home_large_font", today(Plan.upperConditioning), 1.24f)

    @Test fun set() = player("set", squats)
    @Test fun setLongName() = player("set_long_name", longName)
    @Test fun setLargeFont() = player("set_large_font", longName, fontScale = 1.24f)
    @Test fun adjust() = player("adjust", squats, overlay = Overlay.ADJUST)
    @Test fun rest() = player("rest", resting, T0 + 227_000)
    @Test fun restLargeFont() = player("rest_large_font", resting, T0 + 227_000, fontScale = 1.24f)
    @Test fun repsLeft() = player("reps_left", resting, overlay = Overlay.REPS_LEFT)
    @Test fun timed() = player("timed", plank, T0 + 12_000)
    @Test fun hard() = player("interval_hard", intervals, T0 + 9_000)
    @Test fun easy() = player("interval_easy", intervals, T0 + 46_000)
    @Test fun swap() = player("swap", squats, overlay = Overlay.BUSY)
    @Test fun end() = player("end", squats, overlay = Overlay.END)

    /** One swipe up from the set. */
    @Test fun feel() = shoot("feel") {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            FeelBlock(com.akash.agni.data.Feels.byId.getValue("goblet_squat"))
        }
    }

    @Test fun summary() = shoot("summary") {
        val done = SessionEngine.finish(resting, T0 + 2_520_000)
        val summary = Summary(42, 18, 124, 156, 310, completed = true, discarded = false, kept = true)
        PlayerContent(ui(done).copy(summary = summary), T0 + 2_520_000, object : PlayerActions {})
    }

    private fun ambient(name: String, s: Session, now: Long, fontScale: Float = 1f) = shoot(name, fontScale = fontScale) {
        val face = ambientFace(s, LB, now, { if (it > now + 60_000) "10:49" else "10:42" })
        AmbientContent(face, "10:41", Dimmed(burnIn = true))
    }

    @Test fun ambientSet() = ambient("ambient_set", squats, T0 + 1_200_000)
    @Test fun ambientRest() = ambient("ambient_rest", resting, T0 + 210_000)
    @Test fun ambientTimed() = ambient("ambient_intervals", intervals, T0 + 9_000)
    @Test fun ambientLargeFont() = ambient("ambient_large_font", longName, T0 + 600_000, 1.24f)
}

/** The Galaxy Watch Ultra: 480 x 480 px. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-small-notlong-round-watch-340dpi", application = Application::class)
class Watch480ScreenshotTest : WatchScreenshots("480")

/** A small round watch: 384 x 384 px. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi", application = Application::class)
class Watch384ScreenshotTest : WatchScreenshots("384")

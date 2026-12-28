package com.akash.agni.ui.player

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.coach.RepAim
import com.akash.agni.data.DayKind
import com.akash.agni.data.Exercises
import com.akash.agni.data.Feels
import com.akash.agni.data.Guide
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.ui.guide.GuideContent
import com.akash.agni.ui.guide.guideUi
import com.akash.agni.ui.poster.FeelRow
import com.akash.agni.ui.poster.LocalReducedMotion
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetCard
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every state of the workout screens, from sample workouts that go through the same mapping as real ones. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class PlayerScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val guide = Guide.parse(File("src/main/assets/guide.json").readText())
    private val kg20 = WeightUnit.LB.toKg(20.0)
    private val history = listOf(Past("goblet_squat", 1, 1, 11, kg20, 0), Past("goblet_squat", 1, 2, 11, kg20, 0))

    private fun shoot(
        name: String,
        kind: DayKind = DayKind.LEGS,
        dark: Boolean = false,
        fontScale: Float = 1f,
        reduced: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides reduced,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                PosterTheme(kind, dark, content)
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    // ---------- sample workouts ----------

    /** The session at the first set of [exerciseId], with everything before it skipped. */
    private fun at(exerciseId: String, workout: com.akash.agni.data.Workout = Plan.lowerCore): Session {
        var s = SessionEngine.start(workout, workout.id, 0) { SetStart(reps = 12, weightKg = kg20, warmupWeightKg = kg20 / 2) }
        while (s.shownBlock.exerciseId != exerciseId) s = SessionEngine.skipExercise(s, 0)
        return s
    }

    /** Past the warm-up set of the squat: set 1 done, now at set 2. */
    private fun secondSquatSet(): Session {
        var s = SessionEngine.completeSet(at("goblet_squat"), 0)
        s = SessionEngine.skipRest(s, 0)
        s = SessionEngine.completeSet(s, 0)
        return SessionEngine.skipRest(s, 0)
    }

    private fun moment(
        s: Session,
        history: List<Past> = this.history,
        secondsLeft: Int = SessionEngine.secondsLeft(s, 0),
        hard: Boolean = false,
        part: Int = 0,
        heart: Int? = 128,
    ) = Moment(
        s, secondsLeft, part, hard, WeightUnit.LB, history,
        if (history.isEmpty()) RepAim.Coaching("First time. Try 15 to 25 lb. Go heavier if it is easy.", 20)
        else RepAim.Coaching(null, 20, WeightUnit.LB.toKg(25.0), building = true),
        heart,
    )

    @Composable
    private fun Live(m: Moment) = LiveContent(liveUi(m, guide), voiceOn = true, LiveActions())

    @Composable
    private fun Learn(id: String, tab: Int = 0, t: Float = 1f, past: List<Past> = emptyList()) = GuideContent(
        guideUi(id, guide, past, WeightUnit.LB, setOf("cable_pull_through")),
        onBack = {}, onVideo = {}, onUse = {}, onOffer = {},
        topTrailing = { VoiceButton(true) {} },
        action = { PillButton("Start sets", {}, Modifier.fillMaxWidth(), icon = PosterIcons.Play) },
        startTab = tab, startT = t,
    )

    // ---------- learn ----------

    @Test fun learnHow() = shoot("player_learn_how") { Learn("goblet_squat") }

    @Test fun learnMistakes() = shoot("player_learn_mistakes") { Learn("goblet_squat", tab = 1) }

    @Test fun learnEasier() = shoot("player_learn_easier") { Learn("db_rdl", tab = 2) }

    @Test fun learnPullThroughFirst() = shoot("player_learn_rdl_dark", dark = true) { Learn("db_rdl") }

    @Test fun learnStillFigures() = shoot("player_learn_reduced_motion", reduced = true) { Learn("goblet_squat") }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun learnLargeFont() = shoot("player_learn_360_font150", fontScale = 1.5f) { Learn("goblet_squat") }

    @Test fun guideOfAnUpperBodyMove() = shoot("player_guide_row", DayKind.UPPER, reduced = true) {
        Learn("chest_supported_row", past = history)
    }

    // ---------- a set ----------

    @Test fun liveReps() = shoot("player_live") { Live(moment(secondSquatSet())) }

    @Test fun liveRepsDark() = shoot("player_live_dark", dark = true) { Live(moment(secondSquatSet())) }

    @Test fun liveFirstTime() = shoot("player_live_first_time") { Live(moment(at("goblet_squat"), history = emptyList(), heart = null)) }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun liveLargeFont() = shoot("player_live_360_font150", fontScale = 1.5f) { Live(moment(at("chest_supported_row", Plan.upperConditioning))) }

    @Test fun liveHold() = shoot("player_live_plank") { Live(moment(at("plank"), secondsLeft = 22)) }

    @Test fun liveSidePlankSwitch() = shoot("player_live_switch_sides", DayKind.FULL) {
        Live(moment(at("side_plank", Plan.fullBody), secondsLeft = 21))
    }

    @Test fun liveIntervalsHard() = shoot("player_live_hard", DayKind.UPPER) {
        Live(moment(at("bike_intervals", Plan.upperConditioning), secondsLeft = 432, hard = true, part = 18))
    }

    @Test fun liveIntervalsEasy() = shoot("player_live_easy", DayKind.WALK) {
        Live(moment(at("bike_intervals", Plan.upperConditioning), secondsLeft = 400, part = 46))
    }

    @Test fun liveCardio() = shoot("player_live_cardio", DayKind.WALK) {
        Live(moment(at("incline_walk", Plan.inclineWalk), secondsLeft = 1260))
    }

    @Test fun livePaused() = shoot("player_live_paused") {
        Live(moment(SessionEngine.togglePause(at("plank"), 0), secondsLeft = 30))
    }

    // ---------- where you feel it ----------

    /** Every exercise, to look at the picture and the two lines. */
    @Composable
    private fun AllFeels() = androidx.compose.foundation.layout.Column(
        Modifier.background(PosterTheme.colors.sheet).padding(12.dp), Arrangement.spacedBy(10.dp),
    ) {
        Feels.byId.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (id, feel) ->
                    SheetCard(Modifier.width(350.dp)) {
                        Text(Exercises.byId.getValue(id).name, style = PosterType.label)
                        FeelRow(feel)
                    }
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w1110dp-h1750dp-xhdpi")
    fun allFeels() = shoot("feel_all") { AllFeels() }

    @Test
    @Config(qualifiers = "w1110dp-h1750dp-xhdpi")
    fun allFeelsDark() = shoot("feel_all_dark", dark = true) { AllFeels() }

    // ---------- rest ----------

    private fun resting(reps: Int = 12, rir: Int? = 2): Session {
        val s = SessionEngine.setReps(SessionEngine.skipRest(SessionEngine.completeSet(at("goblet_squat"), 0), 0), reps)
        return SessionEngine.rateLast(SessionEngine.completeSet(s, 0), rir)
    }

    @Composable
    private fun Rest(s: Session, left: Int = 48) = RestContent(restUi(moment(s, secondsLeft = left), guide), true, true, RestActions())

    @Test fun rest() = shoot("player_rest", dark = true) { Rest(resting()) }

    @Test fun restNotAnswered() = shoot("player_rest_unanswered", dark = true) { Rest(resting(rir = null)) }

    @Test fun restTooHeavy() = shoot("player_rest_too_heavy", dark = true) { Rest(resting(reps = 5, rir = 0), left = 9) }

    @Test fun restBeforeNextExercise() = shoot("player_rest_next_exercise", dark = true) {
        var s = resting()
        repeat(2) { s = SessionEngine.completeSet(SessionEngine.skipRest(s, 0), 0) }
        Rest(s)
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun restLargeFont() = shoot("player_rest_360_font150", dark = true, fontScale = 1.5f) { Rest(resting()) }

    // ---------- the end ----------

    private val monday = LocalDate.of(2026, 12, 21)

    private fun finished(completed: Boolean, better: Boolean = true) = doneUi(
        "lower_core", Result(44, if (completed) 19 else 4, if (completed) 60 else 0, 128, completed, kcal = 212),
        if (better) listOf(Past("goblet_squat", 8, 1, 13, kg20, 0), Past("goblet_squat", 8, 2, 13, kg20, 0)) else emptyList(), history, WeightUnit.LB, monday,
        (1L..6L).map { monday.minusDays(it) }.toSet() - monday.minusDays(3), monday.minusDays(6), emptyMap(),
    )

    @Test fun done() = shoot("player_done") { DoneContent(finished(true)) {} }

    @Test fun doneDark() = shoot("player_done_dark", dark = true) { DoneContent(finished(true, better = false)) {} }

    @Test fun donePart() = shoot("player_done_part") { DoneContent(finished(false)) {} }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun doneLargeFont() = shoot("player_done_360_font150", fontScale = 1.5f) { DoneContent(finished(true)) {} }

    @Test fun saving() = shoot("player_saving") { MessageContent("Saving.", "One moment.", null, {}) }

    @Test fun saveFailed() = shoot("player_save_failed") {
        MessageContent("Not saved yet.", "Your sets are safe on this phone.", "Try again", {}, "Back to today")
    }

    @Test fun nothingDone() = shoot("player_nothing") {
        MessageContent("Nothing logged.", "That is fine. Start again when you are ready.", "Back to today", {})
    }

    @Test fun anotherIsOpen() = shoot("player_busy_workout", DayKind.UPPER) {
        MessageContent(
            "One is open.",
            "Legs + core is still going. Save what you did there, then start Upper body + intervals.",
            "Save and start", {}, "Not now",
        )
    }

    // ---------- panels ----------

    @Test fun menu() = shoot("player_menu") {
        Live(moment(secondSquatSet()))
        MenuSheet(paused = false, canUndo = true, canGoBack = true, MenuActions(), elapsedSec = 754) {}
    }

    @Test fun swaps() = shoot("player_swaps", DayKind.FULL) {
        Live(moment(at("incline_pushup", Plan.fullBody)))
        SwapSheet(at("incline_pushup", Plan.fullBody).shownBlock.swaps, {}, {})
    }

    @Test fun hurtAsksWhere() = shoot("player_hurt_where") {
        Live(moment(secondSquatSet()))
        HurtSheet(hurtUi(guide, null) { null }, HurtActions())
    }

    @Test fun hurtKnee() = shoot("player_hurt_knee") {
        Live(moment(secondSquatSet()))
        HurtSheet(hurtUi(guide, "knee") { "glute_bridge" }, HurtActions())
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun hurtLargeFont() = shoot("player_hurt_360_font150_dark", dark = true, fontScale = 1.5f) {
        Live(moment(secondSquatSet()))
        HurtSheet(hurtUi(guide, "lower_back") { null }, HurtActions())
    }
}

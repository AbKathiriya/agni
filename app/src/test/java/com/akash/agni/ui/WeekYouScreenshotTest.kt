package com.akash.agni.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.coach.PastSession
import com.akash.agni.coach.SessionKind
import com.akash.agni.data.DayKind
import com.akash.agni.data.GoalType
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.Measurement
import com.akash.agni.data.Plan
import com.akash.agni.data.Reward
import com.akash.agni.data.SetLog
import com.akash.agni.data.Settings
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.WorkoutSession
import com.akash.agni.data.weight
import com.akash.agni.domain.Levels
import com.akash.agni.domain.Review
import com.akash.agni.domain.ReviewAction
import com.akash.agni.domain.RewardProgress
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Tip
import com.akash.agni.domain.TipKind
import com.akash.agni.ui.poster.LocalReducedMotion
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.week.ChangeDayContent
import com.akash.agni.ui.week.DayContent
import com.akash.agni.ui.week.WeekCallbacks
import com.akash.agni.ui.week.WeekContent
import com.akash.agni.ui.week.WeekState
import com.akash.agni.ui.week.WorkoutContent
import com.akash.agni.ui.week.historyItems
import com.akash.agni.ui.week.planLine
import com.akash.agni.ui.week.weekRows
import com.akash.agni.ui.you.DayInfo
import com.akash.agni.ui.you.Lift
import com.akash.agni.ui.you.ReviewContent
import com.akash.agni.ui.you.ReviewText
import com.akash.agni.ui.you.TipsContent
import com.akash.agni.ui.you.YouCallbacks
import com.akash.agni.ui.you.YouContent
import com.akash.agni.ui.you.YouState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** Week and You with sample data, to compare with design/ref/Week.png and You.png. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class WeekYouScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = LocalDate.of(2026, 12, 21)

    private fun shoot(name: String, dark: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                PosterTheme(DayKind.LEGS, dark) {
                    Box(Modifier.fillMaxSize().background(PosterTheme.colors.sheet)) { content() }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    // ---------- Week ----------

    private fun session(id: Long, day: LocalDate, title: String, workoutId: String) = WorkoutSession(
        id = id, day = day.toEpochDay(), workoutId = workoutId, title = title,
        startedAt = day.atTime(18, 40).toInstant(ZoneOffset.UTC).toEpochMilli(),
        endedAt = day.atTime(19, 24).toInstant(ZoneOffset.UTC).toEpochMilli(), kcal = 312.0, avgHr = 128,
    )

    private fun week(unit: WeightUnit = WeightUnit.KG, empty: Boolean = false): WeekState {
        val settings = Settings(weightUnit = unit)
        val past = if (empty) emptyList() else (1L..28L).map { n ->
            val day = monday.minusDays(n)
            PastSession(
                day, Plan.lowerCore.id, SessionKind.STRENGTH,
                day.atTime(18, 40).toInstant(ZoneOffset.UTC), day.atTime(19, 20).toInstant(ZoneOffset.UTC),
            )
        }
        val sessions = if (empty) emptyList() else listOf(
            session(1, monday.minusDays(3), "Whole body", Plan.fullBody.id),
            session(2, monday.minusDays(4), "Walk", "external").copy(externalId = "w", source = "Samsung Health", steps = 4200, distanceM = 2900.0),
        )
        val sets = if (empty) emptyList() else listOf(
            SetLog(sessionId = 1, exerciseId = "leg_press", setIndex = 1, reps = 12, weightKg = 40.0, seconds = 0, day = 0, rir = 2),
            SetLog(sessionId = 1, exerciseId = "leg_press", setIndex = 2, reps = 11, weightKg = 40.0, seconds = 0, day = 0, rir = 1),
        )
        return WeekState(
            today = monday,
            days = weekRows(monday, emptyMap(), monday.minusWeeks(3), past, emptyList(), ZoneOffset.UTC) {
                if (!empty && it == "goblet_squat") settings.weight(12.5) else null
            },
            planLine = planLine(monday.minusWeeks(if (empty) 0 else 3), monday),
            history = historyItems(sessions, sets, ZoneOffset.UTC, settings::weight),
            steps = if (empty) emptyList() else (6L downTo 0L).map { monday.minusDays(it) to 3000L + it * 1100 },
            stepGoal = 8000,
        )
    }

    @Composable private fun Week(state: WeekState) = WeekContent(state, WeekCallbacks())

    @Test fun weekLight() = shoot("week_light") { Week(week()) }
    @Test fun weekDark() = shoot("week_dark", dark = true) { Week(week()) }
    @Test fun weekFirstDay() = shoot("week_first_day") { Week(week(empty = true)) }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun weekLargeFont() = shoot("week_360_font150", fontScale = 1.5f) { Week(week()) }

    @Test
    @Config(qualifiers = "w390dp-h1700dp-xhdpi")
    fun weekWholePage() = shoot("week_whole_lb") { Week(week(WeightUnit.LB)) }

    @Test fun daySheet() = shoot("week_day") { DayContent(week().days.first()) }

    @Test fun workoutSheet() = shoot("week_workout_dark", dark = true) { WorkoutContent(week(WeightUnit.LB).history.first()) }

    @Test
    @Config(qualifiers = "w390dp-h1100dp-xhdpi")
    fun changeDay() = shoot("week_change_day") {
        ChangeDayContent(monday, monday, mapOf(monday.toEpochDay() to "rest"), start = "activity") {}
    }

    // ---------- You ----------

    private fun you(unit: WeightUnit = WeightUnit.KG, empty: Boolean = false, rewardTitle: String = "New running shoes"): YouState {
        val today = LocalDate.of(2026, 12, 23)
        val start = if (empty) today else today.minusDays(60)
        val settings = Settings(startDay = start.toEpochDay(), weightUnit = unit)
        val measurements = if (empty) emptyList() else (0..8).map { i ->
            Measurement(
                id = i + 1L, day = start.toEpochDay() + i * 7L, weightKg = 80.0 - i * .3 + (i % 3) * .25,
                waistIn = 36.0 - i * .19, hipsIn = if (i % 4 == 0) 39.0 - i * .05 else null,
                thighIn = if (i % 4 == 0) 22.0 else null,
            )
        }
        val rewards = if (empty) emptyList() else listOf(
            RewardProgress(Reward(1, rewardTitle, GoalType.WAIST_DOWN_IN, 2.0, 0), 1.5),
            RewardProgress(Reward(2, "Tap to name your reward", GoalType.WORKOUTS, 25.0, 0), 14.0),
            RewardProgress(Reward(3, "Movie night", GoalType.STREAK_DAYS, 7.0, 0, unlockedDay = 1), 9.0),
        )
        val kinds = listOf(DayKind.LEGS, DayKind.WALK, DayKind.UPPER, DayKind.WALK, DayKind.FULL, DayKind.WALK, DayKind.REST)
        val info = { d: LocalDate ->
            val kind = kinds[d.dayOfWeek.value - 1]
            val did = !empty && kind != DayKind.REST && d < today && d.dayOfMonth % 9 != 4
            DayInfo(kind, if (did) kind else null)
        }
        val snapshot = Snapshot(
            settings = settings, today = today, currentWeight = 77.6, target = 1540, maintenance = 2040,
            todayLogs = emptyList(), eaten = 0.0, protein = 0.0, carbs = 0.0, fat = 0.0,
            bank = if (empty) 0 else 260, todaysWorkout = Plan.upperConditioning, workoutDoneToday = false, sessionsThisWeek = 2,
            streak = if (empty) 0 else 12, freezes = if (empty) 1 else 2, history = emptyList(),
            level = Levels.of(if (empty) 0 else 420), measurements = measurements, rewards = rewards, workoutsDone = 14,
        )
        fun w(kg: Double) = settings.weight(kg)
        return YouState(
            today = today, settings = settings, startDay = start, info = info,
            workoutDays = if (empty) emptyList() else (1..20L).map { today.minusDays(it).toEpochDay() },
            measurements = measurements,
            lifts = if (empty) emptyList() else listOf(
                Lift("Goblet squat", "${w(7.5)} × 10 to ${w(12.5)} × 12", .42f, .7f),
                Lift("Lat pulldown", "${w(25.0)} × 12 to ${w(32.5)} × 10", .55f, .72f),
                Lift("Machine shoulder press", "${w(40.0)} × 10 to ${w(60.0)} × 10", .5f, .75f),
            ),
            snapshot = snapshot,
            journal = if (empty) null else JournalEntry(today.toEpochDay(), "Slept well, good session.", 4, 7.5),
            notes = if (empty) emptyList() else listOf(JournalEntry(today.toEpochDay() - 1, "Long day at the desk, walked after dinner.", 3)),
            review = null,
        )
    }

    @Composable private fun You(state: YouState) = YouContent(state, YouCallbacks())

    @Test fun youLight() = shoot("you_light") { You(you()) }
    @Test fun youDark() = shoot("you_dark", dark = true) { You(you()) }
    @Test fun youFirstDay() = shoot("you_first_day") { You(you(empty = true)) }

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun youLargeFont() = shoot("you_360_font150", fontScale = 1.5f) {
        You(you(WeightUnit.LB, rewardTitle = "A weekend in Monterey with the whole family and a long beach walk"))
    }

    @Test
    @Config(qualifiers = "w390dp-h3100dp-xhdpi")
    fun youWholePage() = shoot("you_whole_lb") {
        You(you(WeightUnit.LB, rewardTitle = "A weekend in Monterey with the whole family and a long beach walk"))
    }

    @Test
    @Config(qualifiers = "w390dp-h2000dp-xhdpi")
    fun youWholeFirstDay() = shoot("you_whole_first_day") { You(you(empty = true)) }

    @Test fun review() = shoot("you_review") {
        ReviewContent(
            ReviewText(
                Review(
                    monday.minusDays(7), monday.minusDays(1), 1480, 1540, 6, 7, 4, 5, 6, 2, 3, ReviewAction.STRENGTH,
                ),
                "Weight trend: 0.3 kg down a week.", "Waist, 1″ down since 24 Oct. Now 35″.", "Goblet squat, 12.5 kg × 12",
            ),
        )
    }

    @Test fun tips() = shoot("you_tips_dark", dark = true) {
        TipsContent(
            listOf(
                Tip("kcal_under", TipKind.FOOD, 15, "You're eating too little", "You averaged 1,050 kcal, 490 under target. A protein snack helps close the gap."),
                Tip("steps", TipKind.ACTIVITY, 35, "Steps average 5,240 a day", "A 10-minute walk after lunch and dinner adds about 2,000 steps."),
            ),
        ) {}
    }
}

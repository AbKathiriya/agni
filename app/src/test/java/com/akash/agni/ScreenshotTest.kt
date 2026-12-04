package com.akash.agni

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.data.GoalType
import com.akash.agni.data.Plan
import com.akash.agni.data.Reward
import com.akash.agni.data.Settings
import com.akash.agni.data.ThemeMode
import com.akash.agni.data.AccentPalette
import com.akash.agni.domain.DayStatus
import com.akash.agni.domain.Levels
import com.akash.agni.domain.RewardProgress
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Tip
import com.akash.agni.domain.TipKind
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.ChipRow
import com.akash.agni.ui.components.EmberButton
import com.akash.agni.ui.components.Muted
import com.akash.agni.ui.components.ProgressBar
import com.akash.agni.ui.components.Ring
import com.akash.agni.ui.components.SectionLabel
import com.akash.agni.ui.theme.AgniTheme
import com.akash.agni.ui.theme.NumberStyle
import com.akash.agni.ui.today.TodayContent
import com.akash.agni.ui.rewards.RewardsContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Renders key screens to PNGs (app/build/outputs/roborazzi) so the design can be checked without a
 * phone. Run with: ./gradlew recordRoborazziDebug
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1560dp-xhdpi", application = Application::class)
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 3)

    private fun snapshot(): Snapshot {
        val settings = Settings(startDay = today.minusDays(40).toEpochDay(), startWeightKg = 80.0)
        return Snapshot(
            settings = settings, today = today, currentWeight = 77.6, target = 1540, maintenance = 2040,
            todayLogs = emptyList(), eaten = 1120.0, protein = 68.0, carbs = 140.0, fat = 38.0,
            bank = 260, todaysWorkout = Plan.lowerCore, workoutDoneToday = false, sessionsThisWeek = 2,
            streak = 12, freezes = 2,
            history = (0L..27L).map { DayStatus(today.minusDays(27 - it), onTrack = it % 9 != 4L, usedFreeze = it == 13L) },
            level = Levels.of(420), measurements = emptyList(),
            rewards = listOf(RewardProgress(Reward(title = "New shoes", goalType = GoalType.WAIST_DOWN_IN, target = 2.0, createdDay = 0), 1.4)),
            workoutsDone = 14, todayWorkoutKcal = 0.0,
        )
    }

    private val tips = listOf(
        Tip("protein_low", TipKind.FOOD, 20, "Protein is 24 g a day short", "You averaged 76 g vs 100 g. Easy adds: Greek yogurt (+15 g), 2 boiled eggs (+13 g)."),
        Tip("steps", TipKind.ACTIVITY, 35, "Steps average 5,240 a day", "A 10-minute walk after lunch and dinner adds ~2,000 steps."),
        Tip("streak", TipKind.WIN, 92, "3 strength sessions this week", "That's the full plan."),
    )

    @Composable
    private fun Screen(mode: ThemeMode, palette: AccentPalette, content: @Composable () -> Unit) {
        AgniTheme(mode, palette) {
            // Same as the app: content sits on a background-colored surface that sets the text color.
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
        }
    }

    private fun shoot(name: String, mode: ThemeMode, palette: AccentPalette = AccentPalette.EMBER, content: @Composable () -> Unit) {
        compose.setContent { Screen(mode, palette, content) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun todayDark() = shoot("today_dark", ThemeMode.DARK) {
        TodayContent(snapshot(), HealthConnectManager.Today(steps = 6420L, activeKcal = 310.0), connected = true, tips = tips)
    }

    @Test
    fun todayLight() = shoot("today_light", ThemeMode.LIGHT) {
        TodayContent(snapshot(), HealthConnectManager.Today(steps = 6420L, activeKcal = 310.0), connected = true, tips = tips)
    }

    private fun today(name: String, mode: ThemeMode, palette: AccentPalette) = shoot(name, mode, palette) {
        TodayContent(snapshot(), HealthConnectManager.Today(steps = 6420L, activeKcal = 310.0), connected = true, tips = tips)
    }

    @Test fun pulseDark() = today("palette_pulse_dark", ThemeMode.DARK, AccentPalette.PULSE)
    @Test fun pulseLight() = today("palette_pulse_light", ThemeMode.LIGHT, AccentPalette.PULSE)
    @Test fun voltDark() = today("palette_volt_dark", ThemeMode.DARK, AccentPalette.VOLT)
    @Test fun voltLight() = today("palette_volt_light", ThemeMode.LIGHT, AccentPalette.VOLT)
    @Test fun auroraDark() = today("palette_aurora_dark", ThemeMode.DARK, AccentPalette.AURORA)
    @Test fun auroraLight() = today("palette_aurora_light", ThemeMode.LIGHT, AccentPalette.AURORA)
    @Test fun pulseRewardsDark() = shoot("palette_pulse_rewards_dark", ThemeMode.DARK, AccentPalette.PULSE) { RewardsContent(snapshot()) }
    @Test fun voltRewardsDark() = shoot("palette_volt_rewards_dark", ThemeMode.DARK, AccentPalette.VOLT) { RewardsContent(snapshot()) }

    @Test
    fun rewardsDark() = shoot("rewards_dark", ThemeMode.DARK) { RewardsContent(snapshot()) }

    @Test
    fun rewardsLight() = shoot("rewards_light", ThemeMode.LIGHT) { RewardsContent(snapshot()) }

    @Test
    fun componentsDark() = shoot("components_dark", ThemeMode.DARK) { Gallery() }

    @Test
    fun componentsLight() = shoot("components_light", ThemeMode.LIGHT) { Gallery() }

    @Composable
    private fun Gallery() {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionLabel("Rings")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring(0.35f, 96.dp, 10.dp) { Text("35%", style = NumberStyle.copy(fontSize = 20.sp)) }
                Ring(0.72f, 96.dp, 10.dp) { Text("0:45", style = NumberStyle.copy(fontSize = 22.sp)) }
                Ring(1f, 96.dp, 10.dp, color = Color(0xFF7CC0FF)) { Text("100", style = NumberStyle.copy(fontSize = 20.sp)) }
            }
            AgniCard {
                SectionLabel("Weekly bank")
                ProgressBar(0.65f)
                ProgressBar(0.4f, color = Color(0xFF7CC0FF), height = 6.dp)
                Muted("140 kcal more by Friday unlocks Saturday thali")
            }
            ChipRow(listOf("kg", "lb"), "lb", { it }, {})
            EmberButton("Start workout", {}, icon = Icons.Rounded.PlayArrow)
            Text("Headline style", style = MaterialTheme.typography.headlineLarge)
            Text("Body text in Inter for readability across the app.", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

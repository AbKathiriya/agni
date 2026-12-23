package com.akash.agni.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.coach.GymAlertOfferContent
import com.akash.agni.coach.PainCheckContent
import com.akash.agni.data.CoachSettings
import com.akash.agni.data.DayKind
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.settings.CoachCardActions
import com.akash.agni.ui.settings.CoachCardState
import com.akash.agni.ui.settings.CoachSettingsContent
import com.akash.agni.ui.settings.SleepAccess
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h1500dp-xhdpi", application = Application::class)
class CoachSettingsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val state = CoachCardState(
        coach = CoachSettings(gymAlerts = true),
        usual = listOf(
            "You usually start at 6:40 pm on Mondays.", "You usually start at 6:55 pm on weekdays.", "Other days: your time, 6:30 pm.",
        ),
        sleep = SleepAccess.ASK,
        pain = listOf("lower_back"),
        why = "The next alert is at 5:55 pm.",
    )

    private fun shoot(name: String, dark: Boolean = false, fontScale: Float = 1f, state: CoachCardState = this.state) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                PosterTheme(DayKind.LEGS, dark) {
                    Box(Modifier.fillMaxSize().background(PosterTheme.colors.sheet).padding(16.dp)) {
                        CoachSettingsContent(state, CoachCardActions())
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun coachSettings() = shoot("coach_settings")
    @Test fun coachSettingsDark() = shoot("coach_settings_dark", dark = true, state = state.copy(permitted = false))
    @Test @Config(qualifiers = "w360dp-h2200dp-xhdpi") fun coachSettingsBigText() = shoot("coach_settings_big", fontScale = 1.5f)

    @Test fun coachQuestions() {
        compose.setContent {
            PosterTheme(DayKind.LEGS, false) {
                Column(Modifier.background(PosterTheme.colors.sheet).padding(16.dp)) {
                    GymAlertOfferContent({}, {})
                    PainCheckContent("knee", {}, {}, Modifier.padding(top = 12.dp))
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/coach_questions.png")
    }
}

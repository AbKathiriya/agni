package com.akash.agni.ui.adjust

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.coach.Advice
import com.akash.agni.coach.AdviceKind
import com.akash.agni.coach.Energy
import com.akash.agni.coach.FitWorkout
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.ui.poster.LocalReducedMotion
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class AdjustScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(
        name: String, workout: Workout, minutes: Int, dark: Boolean = false, fontScale: Float = 1f,
        kind: AdviceKind = AdviceKind.PLANNED,
    ) {
        val advice = Advice(workout, workout.id, kind, "Legs are ready.", "Thighs worked yesterday. Train the rest today.")
        val ui = adjustUi(DayKind.LEGS, minutes, Energy.OKAY, advice)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale),
            ) { AdjustContent(ui, dark) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun short() = shoot("adjust_20", FitWorkout.fit(Plan.lowerCore, 20), 20)

    @Test fun full() = shoot("adjust_45", Plan.lowerCore, 45)

    @Test fun dark() = shoot("adjust_dark", FitWorkout.fit(Plan.lowerCore, 20), 20, dark = true)

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun largeFont() =
        shoot("adjust_360_font150", Plan.upperConditioning, 45, fontScale = 1.5f, kind = AdviceKind.OTHER_MUSCLES)
}

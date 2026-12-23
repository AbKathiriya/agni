package com.akash.agni.ui.today

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.coach.AdviceKind
import com.akash.agni.data.Plan
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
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
class TodayScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = TodaySample.monday

    private fun shoot(name: String, data: TodayData, dark: Boolean = false, fontScale: Float = 1f, scrollTo: String? = null) {
        val ui = todayUi(data)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale),
            ) { TodayContent(ui, dark) }
        }
        if (scrollTo != null) compose.onNodeWithText(scrollTo).performScrollTo()
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun legs() = shoot("today_legs", TodaySample.data())

    @Test fun legsDark() = shoot("today_legs_dark", TodaySample.data(), dark = true)

    @Test fun upper() = shoot(
        "today_upper",
        TodaySample.data(
            TodaySample.plan(
                monday.plusDays(2), Plan.upperConditioning, headline = "Upper is ready.",
                reason = "Upper body last worked on Friday. You slept 7 hours.",
            ),
        ),
    )

    @Test fun walk() = shoot(
        "today_walk",
        TodaySample.data(
            TodaySample.plan(
                monday.plusDays(3), Plan.inclineWalk.copy(title = "Easy walk", minutes = 25), AdviceKind.SHORT_SLEEP,
                "Just walk.", "You slept 4.8 hours. Walk at an easy pace.",
            ),
        ),
    )

    private val restDay = TodaySample.data(
        TodaySample.plan(monday.minusDays(1), null, AdviceKind.REST_DAY, "Rest well.", "Rest day."),
        TodaySample.week(monday.minusDays(1)),
    )

    @Test fun rest() = shoot("today_rest", restDay)

    @Test fun done() = shoot(
        "today_done",
        TodaySample.data(
            TodaySample.plan(workout = null, kind = AdviceKind.DONE, headline = "Done for today."),
            TodaySample.week() + TodaySample.done(monday, Plan.lowerCore),
        ),
    )

    @Test fun resume() = shoot(
        "today_resume",
        TodaySample.data().copy(
            session = SessionEngine.start(Plan.lowerCore, "lower_core", 0L) { SetStart() }.copy(blockIndex = 1, set = 2),
        ),
    )

    @Test
    fun belowTheFold() = shoot(
        "today_below",
        TodaySample.data().copy(steps = 6420L, burnedKcal = 310.0, tips = listOf(TodaySample.tip), connected = false),
        scrollTo = "Log an activity",
    )

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun largeFont() = shoot(
        "today_360_font150",
        TodaySample.data(
            TodaySample.plan(
                reason = "Thighs, glutes and hamstrings worked yesterday. Train the rest today.",
                headline = "Whole body day.",
            ),
        ).copy(snap = TodaySample.snapshot(eaten = 12_000.0)),
        fontScale = 1.5f,
    )
}

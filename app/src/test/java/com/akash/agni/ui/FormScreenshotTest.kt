package com.akash.agni.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.data.DayKind
import com.akash.agni.data.Guide
import com.akash.agni.data.WeightUnit
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.figure.Pose
import com.akash.agni.figure.pol
import com.akash.agni.form.Analysis
import com.akash.agni.form.BodyFrame
import com.akash.agni.form.CantTell
import com.akash.agni.form.Finding
import com.akash.agni.form.FormAnalyzer
import com.akash.agni.form.Hint
import com.akash.agni.form.Joints
import com.akash.agni.form.Live
import com.akash.agni.form.Move
import com.akash.agni.form.MoveSummary
import com.akash.agni.form.Pt
import com.akash.agni.form.Stage
import com.akash.agni.ui.form.CameraCheckSettingContent
import com.akash.agni.ui.form.DeniedContent
import com.akash.agni.ui.form.FormScreenName
import com.akash.agni.ui.form.FormUi
import com.akash.agni.ui.form.LiveActions
import com.akash.agni.ui.form.LiveContent
import com.akash.agni.ui.form.ResultActions
import com.akash.agni.ui.form.ResultContent
import com.akash.agni.ui.form.SetupContent
import com.akash.agni.ui.guide.GuideContent
import com.akash.agni.ui.guide.guideUi
import com.akash.agni.ui.poster.LocalReducedMotion
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The camera check screens, with a drawn athlete in place of the camera. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi", application = Application::class)
class FormScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, dark: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale),
            ) {
                PosterTheme(DayKind.LEGS, dark, content)
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    /** The near side of a figure pose as camera points in a 3:4 picture; the far side is the same, unseen. */
    private fun frame(p: Pose, timeMs: Long = 0): BodyFrame {
        val head = pol(pol(p.sh, p.neck, 4.2f), p.tilt, 8.4f)
        val joints = mapOf(
            Joints.NOSE to pol(head, p.tilt + 90f, 5.5f), Joints.EAR to head, Joints.SHOULDER to p.sh,
            Joints.ELBOW to p.el!!, Joints.WRIST to p.ha!!, Joints.HIP to p.hip, Joints.KNEE to p.kn,
            Joints.ANKLE to p.an, Joints.HEEL to pol(p.an, p.foot, -4f), Joints.TOE to pol(p.an, p.foot, 9f),
        )
        val points = MutableList(Joints.COUNT) { Pt(0f, 0f, 0f) }
        for ((n, v) in joints) {
            val at = Pt(.375f + v.x / 130f, .85f - v.y / 130f, .9f)
            points[n] = at
            if (n != Joints.NOSE) points[n + 1] = at.copy(seen = .6f)
        }
        return BodyFrame(timeMs, points, .75f)
    }

    /** Five squats, analysed by the real code; [chest] ends each rep in the figure's chest drop. */
    private fun squats(chest: Boolean): Analysis {
        val motion = ExercisePoses.motion("goblet_squat")!!
        // A still start, five reps of 4 s, a still end.
        val frames = (0..560).map { i ->
            val x = ((i - 20) % 100) / 100f
            val t = if (i < 20 || i >= 520) 0f else if (x < .5f) x * 2 else 2 - x * 2
            val good = motion.pose(t)
            // The back tips on to 55 degrees, past the figure's own chest drop.
            val pose = if (!chest) good else {
                val sh = pol(good.hip, good.lean + (55f - 29f) * t, 29f)
                val moved = sh - good.sh
                good.copy(sh = sh, el = good.el!! + moved, ha = good.ha!! + moved)
            }
            frame(pose, i * 40L)
        }
        return FormAnalyzer.analyze(Move.GOBLET_SQUAT, frames)
    }

    private val none = LiveActions({}, {}, {}, {}, {})
    private val noResult = ResultActions({}, {}, {}, {})

    private fun result(a: Analysis) =
        FormUi(Move.GOBLET_SQUAT, FormScreenName.RESULT, Live(Stage.DONE, result = a), real = a.count)

    private val recording = FormUi(
        Move.GOBLET_SQUAT, FormScreenName.LIVE,
        Live(Stage.RECORDING, Hint.OK, count = 4, title = "Lift your chest.", line = "Next rep: keep the dumbbell close and your elbows down."),
        front = false, frame = frame(ExercisePoses.motion("goblet_squat")!!.pose(1f)),
    )

    @Test fun setup() = shoot("form_setup") { SetupContent(Move.PUSH_UP, {}, {}) }

    @Test fun setupDark() = shoot("form_setup_dark", dark = true) { SetupContent(Move.GOBLET_SQUAT, {}, {}) }

    @Test fun denied() = shoot("form_denied") { DeniedContent({}, {}, {}) }

    @Test fun live() = shoot("form_live", dark = true) { LiveContent(recording, true, none) {} }

    @Test fun liveFraming() = shoot("form_live_framing", dark = true) {
        val ui = recording.copy(live = Live(hint = Hint.STEP_BACK, title = "Get in place.", line = com.akash.agni.form.CheckSession.SETUP_LINE))
        LiveContent(ui, true, none) {}
    }

    @Test @Config(qualifiers = "w844dp-h390dp-land-xhdpi") fun liveSideways() =
        shoot("form_live_sideways", dark = true) { LiveContent(recording, false, none) {} }

    @Test fun resultWithFix() {
        val a = squats(chest = true)
        assertTrue("$a", a.cantTell == null && a.fixes.isNotEmpty())
        shoot("form_result") { ResultContent(result(a), "Back to the set", noResult) }
    }

    @Test fun resultGoodDark() {
        val a = squats(chest = false)
        assertTrue("$a", a.cantTell == null && a.fixes.isEmpty() && a.reps.size == 5)
        shoot("form_result_good_dark", dark = true) { ResultContent(result(a), "Back", noResult) }
    }

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi") fun resultLargeText() {
        val a = squats(chest = true)
        val two = a.copy(good = null, fixes = a.fixes + Finding(com.akash.agni.form.Check.SQUAT_HEELS, listOf(1, 2, 3)))
        shoot("form_result_large", fontScale = 1.5f) { ResultContent(result(two), "Back to the set", noResult) }
    }

    @Test fun cantTell() = shoot("form_cant_tell") {
        ResultContent(result(Analysis(Move.GOBLET_SQUAT, CantTell.HIDDEN)), "Back to the set", noResult)
    }

    @Test fun setting() = shoot("form_setting") {
        Surface(color = PosterTheme.colors.sheet) {
            CameraCheckSettingContent(
                true, listOf(MoveSummary(Move.GOBLET_SQUAT, 5, 5, 0), MoveSummary(Move.PLANK, 1, 0, 1)),
            ) {}
        }
    }

    private val guide = Guide.parse(File("src/main/assets/guide.json").readText())

    @Composable
    private fun Learn() = GuideContent(
        guideUi("goblet_squat", guide, emptyList(), WeightUnit.LB),
        onBack = {}, onVideo = {}, onUse = {}, onOffer = {},
        action = { PillButton("Start sets", {}, Modifier.fillMaxWidth(), icon = PosterIcons.Play) },
        onCheckForm = {},
    )

    @Test fun learnWithCheck() = shoot("form_learn") { Learn() }

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi") fun learnWithCheckLargeText() =
        shoot("form_learn_large", fontScale = 1.5f) { Learn() }

    /** ML Kit must have no way to send its usage numbers: the phone app keeps the check on the phone. */
    @Test fun noTelemetryTransport() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES)
        val names = info.services.orEmpty().map { it.name }
        assertTrue("the manifest was not read", names.any { it.endsWith("AgniWearService") })
        assertTrue(names.toString(), names.none { it.contains("TransportBackendDiscovery") })
    }
}

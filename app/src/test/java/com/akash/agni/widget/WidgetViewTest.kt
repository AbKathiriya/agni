package com.akash.agni.widget

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.akash.agni.MainActivity
import com.akash.agni.coach.AdviceKind
import com.akash.agni.data.Plan
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.ui.today.TodaySample
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The widgets as the launcher gets them: Glance makes RemoteViews, which are inflated, read, tapped and drawn. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w420dp-h800dp-xhdpi", application = Application::class)
class WidgetViewTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private val planned = widgetState(TodaySample.plan(), TodaySample.snapshot(), null)

    private fun inflate(width: Int, height: Int, host: Context = app, content: @Composable () -> Unit): View {
        val views = runBlocking {
            GlanceRemoteViews().compose(app, DpSize(width.dp, height.dp), content = content).remoteViews
        }
        val parent = FrameLayout(host)
        val view = views.apply(host, parent)
        parent.addView(view)
        val d = app.resources.displayMetrics.density
        val w = (width * d).toInt()
        val h = (height * d).toInt()
        parent.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        parent.layout(0, 0, w, h)
        return parent
    }

    private fun View.all(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun View.texts(): List<String> =
        all().filterIsInstance<TextView>().filter { it.visibility == View.VISIBLE }.map { it.text.toString() }
            .filter { it.isNotEmpty() }

    /** Taps everything that can be tapped and returns where each tap went. */
    private fun View.taps(): List<Intent> = all().filter { it.hasOnClickListeners() }.mapNotNull {
        it.performClick()
        shadowOf(app).nextStartedActivity
    }

    private fun List<Intent>.addresses() = map { it.dataString }.toSet()

    @Test
    fun startAndLogFoodGoToTheirOwnPlaces() {
        val view = inflate(250, 180) { TodayWidgetContent(planned) }
        assertTrue(view.texts().containsAll(listOf("Legs are ready.", "Start", "410 kcal left today", "68 g protein of 100 g", "Log food")))
        val taps = view.taps()
        assertEquals(
            setOf("agni://widget/app", "agni://widget/food", startWorkout(app, planned).dataString),
            taps.addresses(),
        )
        assertEquals(
            WidgetStartActivity::class.java.name,
            taps.first { it.dataString!!.startsWith("agni://widget/start") }.component?.className,
        )
    }

    @Test
    fun theButtonsUseImmutablePendingIntents() {
        inflate(250, 180) { TodayWidgetContent(planned) }
        for (intent in listOf(openApp(app), openFood(app), startWorkout(app, planned))) {
            val pending = PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            assertNotNull(intent.dataString, pending)
            assertTrue(intent.dataString, shadowOf(pending).flags and PendingIntent.FLAG_IMMUTABLE != 0)
        }
    }

    @Test
    fun theSmallestWidgetStillHasBothButtons() {
        val view = inflate(110, 110) { TodayWidgetContent(planned) }
        assertTrue(view.texts().containsAll(listOf("Start", "410 kcal left today", "Log food")))
        assertTrue("68 g protein of 100 g" !in view.texts())
    }

    @Test
    fun aPrivateWidgetShowsNoNumbers() {
        val view = inflate(250, 180) { TodayWidgetContent(planned.shownOn(2)) }
        assertEquals(listOf("Agni", "Open the app to see today."), view.texts())
        assertEquals(setOf("agni://widget/app"), view.taps().addresses())
    }

    @Test
    fun theFoodWidgetOpensFood() {
        val view = inflate(160, 90) { FoodWidgetContent(planned) }
        assertEquals(listOf("410 kcal left today", "Log food"), view.texts())
        assertTrue("agni://widget/food" in view.taps().addresses())
    }

    @Test
    fun startOpensThePlayerButNeverASecondWorkout() {
        val tap = startWorkout(app, planned)
        fun plan(intent: Intent) =
            intent.getBundleExtra("android-support-nav:controller:deepLinkExtras")?.getString("plan")
        val today = TodaySample.monday.toEpochDay()
        val fresh = afterStartTap(app, tap, today, running = null)
        assertEquals(MainActivity::class.java.name, fresh.component?.className)
        assertEquals(Plan.valueOf(Plan.lowerCore), plan(fresh))
        assertEquals("upper", plan(afterStartTap(app, tap, today, running = "upper")))
        assertEquals(null, plan(afterStartTap(app, tap, today + 1, running = null)))
    }

    // ---------- pictures ----------

    /** Roborazzi draws a view only inside an activity. */
    private fun shoot(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = inflate(width, height, activity, content)
        activity.setContentView(view, ViewGroup.LayoutParams(view.width, view.height))
        shadowOf(Looper.getMainLooper()).idle()
        view.captureRoboImage("src/test/screenshots/$name.png")
    }

    private val running = SessionEngine.start(Plan.lowerCore, Plan.valueOf(Plan.lowerCore), 0L) { SetStart() }
    private val resume = widgetState(TodaySample.plan(), TodaySample.snapshot(eaten = 1660.0), running)
    private val rest = widgetState(
        TodaySample.plan(workout = null, kind = AdviceKind.REST_DAY, headline = "Rest today.", planned = null),
        TodaySample.snapshot(), null,
    )

    @Test fun small() = shoot("widget_2x2", 170, 180) { TodayWidgetContent(planned) }
    @Test fun smallest() = shoot("widget_2x2_min", 110, 110) { TodayWidgetContent(planned) }
    @Test fun wide() = shoot("widget_4x2", 360, 180) { TodayWidgetContent(planned) }
    @Test fun wideShort() = shoot("widget_4x2_min", 250, 110) { TodayWidgetContent(planned) }
    @Test fun tall() = shoot("widget_4x3", 360, 280) { TodayWidgetContent(planned) }
    @Test fun paused() = shoot("widget_4x2_resume_over", 360, 180) { TodayWidgetContent(resume) }
    @Test fun restDay() = shoot("widget_2x2_rest", 170, 180) { TodayWidgetContent(rest) }
    @Test fun firstRun() = shoot("widget_2x2_first_run", 170, 180) { TodayWidgetContent(WidgetState.EMPTY) }
    @Test fun food() = shoot("widget_food", 170, 90) { FoodWidgetContent(planned) }

    @Test
    @Config(qualifiers = "+night")
    fun dark() = shoot("widget_4x2_dark", 360, 180) { TodayWidgetContent(planned) }
}

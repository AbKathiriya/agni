package com.akash.agni.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import com.akash.agni.TestDb
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Engine
import com.akash.agni.domain.Today
import com.akash.agni.foodLog
import com.akash.agni.session
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(FlowPreview::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WidgetUpdateTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))

    @get:Rule
    val t = TestDb()

    @Test
    fun loggedFoodAndAFinishedWorkoutReachTheWidgets() = runBlocking {
        val today = Today()
        val states = widgetStates(
            CoachBrain(t.db, t.settings, today), Engine(t.db, t.settings, today), t.db, today,
            MutableStateFlow(null), MutableStateFlow(null),
        ).produceIn(this)
        val before = withTimeout(10_000) { states.receive() }

        t.add(foodLog(t.daysAgo(0), 300.0))
        val eaten = withTimeout(10_000) {
            var s = states.receive()
            while (s.food == before.food) s = states.receive()
            s
        }
        assertNotEquals(before.food?.left, eaten.food?.left)

        t.add(session(t.daysAgo(0)))
        val done = withTimeout(10_000) {
            var s = states.receive()
            while (s.button != null) s = states.receive()
            s
        }
        assertEquals("Legs, done.", done.title)
        t.assumeSameDay()
        states.cancel()
    }

    @Test
    fun theMidnightAlarmDoesNotWakeThePhone() {
        val now = ZonedDateTime.of(2027, 1, 4, 22, 0, 0, 0, ZoneId.of("America/Los_Angeles"))
        scheduleMidnight(app, now)
        scheduleMidnight(app, now)
        val alarm = alarms.scheduledAlarms.single()
        assertEquals(AlarmManager.RTC, alarm.type)
        assertEquals(now.plusHours(2).toInstant().toEpochMilli() + 1_000, alarm.triggerAtTime)
        cancelMidnight(app)
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun theWidgetsAreForTheHomeScreenOnly() {
        for (receiver in listOf(TodayWidgetReceiver::class.java, FoodWidgetReceiver::class.java)) {
            val info = app.packageManager.getReceiverInfo(ComponentName(app, receiver), PackageManager.GET_META_DATA)
            val xml = info.loadXmlMetaData(app.packageManager, "android.appwidget.provider")!!
            while (xml.name != "appwidget-provider") xml.next()
            val android = "http://schemas.android.com/apk/res/android"
            assertEquals(
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                xml.getAttributeIntValue(android, "widgetCategory", 0),
            )
            assertEquals(0, xml.getAttributeIntValue(android, "updatePeriodMillis", -1))
        }
    }

    @Test
    fun aChangedTimeZoneReachesTheWidgets() {
        val found = app.packageManager.queryBroadcastReceivers(
            Intent(Intent.ACTION_TIMEZONE_CHANGED).setPackage(app.packageName), 0,
        ).map { it.activityInfo.name }
        assertTrue(TodayWidgetReceiver::class.java.name in found)
        assertTrue(FoodWidgetReceiver::class.java.name in found)
    }

    @Test
    fun withoutAWidgetNothingIsDrawnOrScheduled() {
        runBlocking { updateWidgets(app) }
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertNull(shadowOf(app).nextStartedActivity)
    }
}

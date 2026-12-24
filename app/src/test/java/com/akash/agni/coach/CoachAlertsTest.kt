package com.akash.agni.coach

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import com.akash.agni.TestDb
import com.akash.agni.data.Guide
import com.akash.agni.data.Meal
import com.akash.agni.data.Plan
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.Today
import com.akash.agni.foodLog
import com.akash.agni.measurement
import com.akash.agni.session
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager

/** The gym alerts on the phone, with a clock of the test's own. SDK 33: notifications need the permission. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = Application::class)
class CoachAlertsTest {

    @get:Rule
    val t = TestDb()

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var zone: ZoneId = ZoneId.of("America/Los_Angeles")
    private var running = false
    private var watchStarted: Long? = null
    /** Monday, a leg day. */
    private val monday = LocalDate.of(2027, 1, 4)
    private var now: Instant = at(monday, 9)

    private fun at(day: LocalDate, hour: Int, minute: Int = 0): Instant =
        LocalDateTime.of(day, LocalTime.of(hour, minute)).atZone(zone).toInstant()

    private val today = Today { LocalDateTime.ofInstant(now, zone).toLocalDate() }
    private val guide by lazy {
        Guide.load { name -> listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name")).first { it.exists() }.inputStream() }
    }
    private val brain by lazy {
        CoachBrain(
            t.db, t.settings, today, zone = { zone }, clock = { LocalDateTime.ofInstant(now, zone).toLocalTime() },
            guide = { guide },
        )
    }
    private val alerts by lazy {
        CoachAlerts(app, t.db, t.settings, brain, Schedule(t.settings), today, scope, { running }, { now }, { zone }, { watchStarted })
    }

    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val gym: Notification? get() = notifications.getNotification(CoachAlerts.ID_GYM)
    private fun alarm(): Instant =
        Instant.ofEpochMilli(shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single().triggerAtTime)
    private fun log() = runBlocking { t.db.coach().alertsSince(0) }
    private fun replan() = runBlocking { alerts.replan() }
    private fun ring(day: LocalDate, hour: Int, minute: Int = 0) {
        now = at(day, hour, minute)
        runBlocking { alerts.handle(Intent(CoachAlerts.ALARM)) }
    }
    private fun title(n: Notification?) = n?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun actions(n: Notification?) = n?.actions.orEmpty().map { it.title.toString() }
    private fun press(n: Notification?, label: String): Intent =
        shadowOf(n!!.actions.first { it.title.toString() == label }.actionIntent).savedIntent
    private fun planOf(day: LocalDate) = runBlocking {
        Plan.valueOf(Plan.forDate(day, t.settings.settings.first().planOverrides))
    }

    @Before
    fun setUp() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        t.settings.updateCoach { it.copy(gymAlerts = true) }
        t.settings.importRaw(t.settings.exportRaw() + ("plan_start_day" to monday.toEpochDay() - 14))
    }

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun theAlarmIsSetFortyFiveMinutesBeforeTheUsualTime() {
        replan()
        assertEquals(at(monday, 17, 45), alarm())
        assertNull("planning sends nothing", gym)
        assertTrue(log().isEmpty())
    }

    @Test
    fun anAlarmThatIsTooEarlySendsNothing() {
        ring(monday, 12)
        assertNull(gym)
        assertEquals(at(monday, 17, 45), alarm())
    }

    @Test
    fun theFirstAlertAndTheLastCallAreTheOnlyTwo() {
        ring(monday, 17, 45)
        assertEquals("Legs today, 6:30", title(gym))
        assertEquals(listOf("Start", "20 min", "Tomorrow"), actions(gym))
        assertNotNull(gym!!.getLargeIcon())
        assertEquals(CoachAlerts.CHANNEL, gym!!.channelId)
        assertEquals(at(monday, 19, 30), alarm())

        ring(monday, 19, 30)
        assertEquals("Start the short one first", "20 min", actions(gym).first())
        assertEquals(listOf("GYM_SOON", "LAST_CALL"), log().map { it.kind })
        assertEquals(at(monday.plusDays(1), 4, 5), alarm())

        ring(monday, 20, 45)
        assertEquals(2, log().size)
    }

    @Test
    fun nothingWithoutThePermissionOrWhenSwitchedOff() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.setNotificationsEnabled(false)
        ring(monday, 17, 45)
        assertNull(gym)
        assertTrue("an alert that nobody sees must not count as ignored", log().isEmpty())
        assertEquals(at(monday.plusDays(1), 4, 5), alarm())
        assertEquals("Notifications are off for Agni. Allow them to get alerts.", runBlocking { alerts.whyNoAlert() })

        notifications.setNotificationsEnabled(true)
        runBlocking { t.settings.updateCoach { it.copy(gymAlerts = false) } }
        replan()
        assertEquals(at(monday.plusDays(1), 4, 5), alarm())
        assertEquals("Gym alerts are off.", runBlocking { alerts.whyNoAlert() })
    }

    @Test
    fun quietHoursSilenceBothAlerts() {
        runBlocking { t.settings.updateCoach { it.copy(quietFrom = LocalTime.of(17, 0)) } }
        replan()
        assertEquals(at(monday.plusDays(1), 4, 5), alarm())
    }

    @Test
    fun aFinishedOrRunningWorkoutEndsTheAlerts() {
        ring(monday, 17, 45)
        running = true
        replan()
        assertNull("the alert goes away when you start", gym)
        assertEquals("A workout is running.", runBlocking { alerts.whyNoAlert() })
        running = false
        t.add(session(monday.toEpochDay(), startedAt = at(monday, 18).toEpochMilli(), endedAt = at(monday, 19).toEpochMilli()))
        ring(monday, 19, 30)
        assertEquals(1, log().size)
        assertEquals("You already trained today.", runBlocking { alerts.whyNoAlert() })
    }

    @Test
    fun aRestDaySaysWhy() {
        now = at(monday.minusDays(1), 12)
        replan()
        assertEquals("Today is a rest day.", runBlocking { alerts.whyNoAlert() })
        assertEquals(at(monday, 4, 5), alarm())
    }

    @Test
    fun otherRemindersShareTheLimitOfTwo() {
        // He weighs in on Mondays.
        t.add(measurement(monday.toEpochDay() - 7, 80.0), measurement(monday.toEpochDay() - 14, 80.4))
        ring(monday, 7, 30)
        assertNotNull(notifications.getNotification(CoachAlerts.ID_WEIGH))
        ring(monday, 17, 45)
        assertEquals("Legs today, 6:30", title(gym))
        ring(monday, 19, 30)
        assertEquals("the weigh-in used the second place", listOf("WEIGH", "GYM_SOON"), log().map { it.kind })
    }

    @Test
    fun theDinnerReminderWaitsForRoom() {
        runBlocking { t.settings.updateCoach { it.copy(mealReminder = true) } }
        for (d in 1L..5L) t.add(foodLog(monday.toEpochDay() - d, 500.0, Meal.LUNCH), foodLog(monday.toEpochDay() - d, 500.0, Meal.BREAKFAST))
        ring(monday, 17, 45)
        ring(monday, 19, 30)
        ring(monday, 20, 45)
        assertNull("two gym alerts were sent already", notifications.getNotification(CoachAlerts.ID_MEAL))

        // A day later, on a walk day with the gym alerts off, it is the only one.
        runBlocking { t.settings.updateCoach { it.copy(gymAlerts = false) } }
        ring(monday.plusDays(1), 20, 45)
        assertEquals("Log your dinner", title(notifications.getNotification(CoachAlerts.ID_MEAL)))
    }

    @Test
    fun threeDaysWithoutAnAnswerMeanOneAlertADay() {
        for (d in 0L..2L) ring(monday.plusDays(d), 17, 45)
        val friday = monday.plusDays(4)
        ring(friday, 17, 45)
        val before = log().size
        assertEquals("one for each of the four days", 4, before)
        ring(friday, 19, 30)
        assertEquals(before, log().size)
    }

    @Test
    fun tomorrowMovesTheWorkoutAndUndoPutsItBack() {
        ring(monday, 17, 45)
        val tomorrow = press(gym, "Tomorrow")
        runBlocking { alerts.handle(tomorrow) }
        assertEquals("Moved to Tuesday.", title(gym))
        assertEquals("incline_walk", planOf(monday))
        assertEquals("lower_core", planOf(monday.plusDays(1)))
        assertEquals("TOMORROW", log().single().response)
        assertEquals("no last call after a move", at(monday.plusDays(1), 4, 5), alarm())

        runBlocking { alerts.handle(press(gym, "Undo")) }
        assertEquals("lower_core", planOf(monday))
        assertEquals("incline_walk", planOf(monday.plusDays(1)))
        assertEquals("TAPPED", log().single().response)
        assertNull(gym)
    }

    @Test
    fun aWorkoutCanOnlyMoveTwiceAWeek() {
        ring(monday, 17, 45)
        val press = press(gym, "Tomorrow")
        runBlocking {
            repeat(2) { t.db.coach().insertAlert(com.akash.agni.data.CoachAlert(at = at(monday, 9).toEpochMilli(), kind = "GYM_SOON", response = "TOMORROW", day = monday.toEpochDay())) }
            alerts.handle(press)
        }
        assertEquals("Not moved", title(gym))
        assertEquals("lower_core", planOf(monday))
    }

    @Test
    fun theStartButtonsOpenThePlayerAndAreNoted() {
        ring(monday, 17, 45)
        val short = press(gym, "20 min")
        assertEquals("lower_core", short.getBundleExtra("android-support-nav:controller:deepLinkExtras")!!.getString("plan"))
        assertTrue(short.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
        runBlocking { alerts.opened(short)!!.join() }
        assertEquals("SHORT", log().single().response)
        assertTrue(runBlocking { brain.plan.first() }.advice.workout!!.minutes <= 20)
        assertEquals(at(monday.plusDays(1), 4, 5), alarm())
        assertNull("the same intent is not counted twice", alerts.opened(short))
    }

    @Test
    fun aSwipeCountsAsIgnored() {
        ring(monday, 17, 45)
        runBlocking { alerts.handle(shadowOf(gym!!.deleteIntent).savedIntent) }
        assertEquals("NONE", log().single().response)
        assertEquals(at(monday, 19, 30), alarm())
    }

    @Test
    fun aRestartOrATimeZoneChangePlansAgain() {
        runBlocking { alerts.handle(Intent(Intent.ACTION_BOOT_COMPLETED)) }
        assertEquals(at(monday, 17, 45), alarm())
        val before = alarm()
        // Eight hours west becomes five: 17:45 comes three hours sooner.
        zone = ZoneId.of("America/New_York")
        runBlocking { alerts.handle(Intent(Intent.ACTION_TIMEZONE_CHANGED)) }
        assertEquals(before.minusSeconds(3 * 3600), alarm())

        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED)) {
            val found = app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            assertTrue(action, found.any { it.activityInfo.name == CoachReceiver::class.java.name })
        }
    }

    @Test
    fun theTimesFollowTheClockAcrossDaylightSaving() {
        // Clocks jump forward at 2:00 on Sunday 14 March 2027.
        now = at(LocalDate.of(2027, 3, 13), 22)
        runBlocking { Schedule(t.settings).set(LocalDate.of(2027, 3, 14), Plan.lowerCore) }
        replan()
        assertEquals(Instant.parse("2027-03-14T11:05:00Z"), alarm())
        now = at(LocalDate.of(2027, 3, 14), 9)
        replan()
        assertEquals(Instant.parse("2027-03-15T00:45:00Z"), alarm())
    }

    @Test
    fun choosingATimeRestartsPausedAlerts() {
        runBlocking {
            for (d in 1L..8L) t.db.coach().insertAlert(
                com.akash.agni.data.CoachAlert(at = at(monday.minusDays(d), 17, 45).toEpochMilli(), kind = "GYM_SOON", day = monday.toEpochDay() - d),
            )
            t.db.coach().insertAlert(
                com.akash.agni.data.CoachAlert(at = at(monday.minusDays(1), 18).toEpochMilli(), kind = "ASK_TIME", day = monday.toEpochDay() - 1),
            )
        }
        replan()
        assertEquals("paused", at(monday.plusDays(1), 4, 5), alarm())
        runBlocking {
            t.settings.updateCoach { it.copy(useMyTime = true, myTime = LocalTime.of(12, 0)) }
            alerts.timeChosen()
        }
        assertEquals(at(monday, 11, 15), alarm())
    }

    private fun nextAlarm() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
    private val extras = "android-support-nav:controller:deepLinkExtras"

    @Test
    fun theAlarmIsExactWhenAndroidAllowsIt() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        replan()
        assertEquals(0L, nextAlarm().windowLengthMs)
        assertTrue(nextAlarm().isAllowWhileIdle)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        replan()
        assertTrue(nextAlarm().windowLengthMs != 0L)
    }

    @Test
    fun aLateAlarmStillSendsTheFirstAlert() {
        ring(monday, 18, 40)
        assertEquals("GYM_SOON", log().single().kind)
    }

    @Test
    fun startOpensTodayWhenTheAdviceHasChanged() {
        ring(monday, 17, 45)
        val start = press(gym, "Start")
        runBlocking { Schedule(t.settings).set(monday, Plan.upperConditioning) }
        runBlocking { alerts.opened(start)!!.join() }
        assertNull(start.getBundleExtra(extras))
        assertNull(start.getIntArrayExtra("android-support-nav:controller:deepLinkIds"))
        assertEquals("START", log().single().response)
    }

    @Test
    fun startStillOpensThePlayerWhenNothingChanged() {
        ring(monday, 17, 45)
        val start = press(gym, "Start")
        runBlocking { alerts.opened(start)!!.join() }
        assertEquals("lower_core", start.getBundleExtra(extras)!!.getString("plan"))
    }

    @Test
    fun openingFromRecentsDoesNotPressTheButtonAgain() {
        ring(monday, 17, 45)
        val start = press(gym, "Start").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(alerts.opened(start))
        assertNull(start.getBundleExtra(extras))
        assertNull(start.getIntArrayExtra("android-support-nav:controller:deepLinkIds"))
    }

    /** A widget's Start carries no response, only the player. Recents must not start a workout by itself. */
    @Test
    fun openingFromRecentsDoesNotStartTheWidgetsWorkoutAgain() {
        val start = Intent().showScreen(CoachAlerts.PLAYER, "lower_core").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertNull(alerts.opened(start))
        assertNull(start.getBundleExtra(extras))
        assertNull(start.getIntArrayExtra("android-support-nav:controller:deepLinkIds"))
    }

    @Test
    fun aWorkoutOnTheWatchStopsTheAlertsForThreeHoursAtMost() {
        watchStarted = at(monday, 17, 30).toEpochMilli()
        ring(monday, 17, 45)
        assertNull(gym)
        assertEquals("A workout is running.", runBlocking { alerts.whyNoAlert() })
        assertEquals(at(monday, 20, 30), alarm())
        watchStarted = at(monday, 12).toEpochMilli()
        ring(monday, 17, 45)
        assertNotNull(gym)
    }
}

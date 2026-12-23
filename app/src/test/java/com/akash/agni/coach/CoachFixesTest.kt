package com.akash.agni.coach

import android.app.Application
import android.content.Context
import com.akash.agni.TestDb
import com.akash.agni.data.CoachSettings
import com.akash.agni.data.Plan
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.PainLog
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.SessionSaver
import com.akash.agni.domain.Today
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.session
import com.akash.agni.setLog
import com.akash.agni.ui.settings.CoachTime
import com.akash.agni.ui.settings.NotificationFix
import com.akash.agni.ui.settings.notificationFix
import com.akash.agni.ui.settings.withTime
import com.akash.agni.wear.WearSync
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class CoachFixesTest {

    @get:Rule
    val t = TestDb()

    private val app get() = RuntimeEnvironment.getApplication()
    private fun brain() = CoachBrain(t.db, t.settings, Today { t.today }, clock = { LocalTime.of(12, 0) })
    private fun pain() = PainLog(t.db, Today { t.today })

    private fun trained(daysAgo: Long) = runBlocking {
        Schedule(t.settings).set(t.today, Plan.lowerCore)
        val id = t.add(session(t.daysAgo(daysAgo), "lower_core"))
        t.add(*(1..3).map { setLog("leg_curl", t.daysAgo(daysAgo), 15, 30.0, it, id) }.toTypedArray())
    }

    @Test
    fun aComebackLowersTheWeightThatTheWatchFillsIn() = runBlocking {
        trained(14)
        val wear = WearSync(app, t.db, t.settings, t.engine, SessionSaver(t.db, HealthConnectManager(app), t.engine), brain())
        val hint = wear.todayPlan().hints.getValue("leg_curl")
        assertTrue("${hint.weightKg}", hint.weightKg < 30.0)
        assertTrue(hint.hint!!, "lighter" in hint.hint!!)
    }

    @Test
    fun aBreakOfMoreThanEightWeeksIsAComeback() = runBlocking {
        trained(70)
        assertEquals(AdviceKind.COMEBACK, brain().plan.first().advice.kind)
    }

    @Test
    fun itWasNothingTakesBackOnlyTheNewReport() = runBlocking {
        val log = pain()
        log.report("knee", null)
        log.undo("knee")
        assertTrue(log.areas.first().isEmpty())
        log.report("knee", null)
        log.report("knee", "goblet_squat")
        log.undo("knee")
        assertEquals(setOf("knee"), log.areas.first())
    }

    @Test
    fun theLastReadNightIsUsedWhenAReadFails() = runBlocking {
        var answer: Double? = 5.5
        val sleep = RememberedSleep(t.settings) { answer }
        assertEquals(5.5, sleep.hours(t.today)!!, 0.0)
        answer = null
        assertEquals(5.5, sleep.hours(t.today)!!, 0.0)
        assertNull(sleep.hours(t.today.plusDays(1)))
    }

    @Test
    fun theOldVoiceSwitchIsTakenOverOnce() = runBlocking {
        val old = app.getSharedPreferences("coach", Context.MODE_PRIVATE)
        old.edit().putBoolean("voice", false).commit()
        t.settings.takeOverCoachVoice(old)
        assertEquals(false, t.settings.coachVoice.first())
        assertEquals("it is exported now", false, t.settings.exportRaw()["coach_voice"])
        t.settings.setCoachVoice(true)
        t.settings.takeOverCoachVoice(old)
        assertEquals(true, t.settings.coachVoice.first())
    }

    @Test
    fun aTimeYouSetIsUsed() {
        val set = CoachSettings().withTime(CoachTime.MINE, LocalTime.of(6, 40))
        assertTrue(set.useMyTime)
        assertEquals(LocalTime.of(6, 40), set.myTime)
        assertEquals(false, CoachSettings().withTime(CoachTime.QUIET_TO, LocalTime.of(6, 0)).useMyTime)
    }

    @Test
    fun allowNotificationsGoesWhereItCanHelp() {
        assertEquals(NotificationFix.ASK, notificationFix(33, granted = false, channelOff = false))
        assertEquals(NotificationFix.APP_SETTINGS, notificationFix(32, granted = true, channelOff = false))
        assertEquals(NotificationFix.CHANNEL_SETTINGS, notificationFix(34, granted = true, channelOff = true))
    }
}

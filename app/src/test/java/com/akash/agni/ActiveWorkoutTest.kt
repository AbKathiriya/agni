package com.akash.agni

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.withTransaction
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.WorkoutSession
import com.akash.agni.domain.SessionSaver
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.sync.Device
import com.akash.agni.sync.EndedWorkouts
import com.akash.agni.sync.LiveState
import com.akash.agni.sync.LiveSync
import com.akash.agni.player.SessionCodec
import com.akash.agni.player.SessionStore
import com.akash.agni.ui.workout.PlayerViewModel
import com.akash.agni.workout.ActiveWorkout
import com.akash.agni.workout.WorkoutAlerts
import com.akash.agni.workout.WorkoutReceiver
import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowAlarmManager

/** The running workout: what survives, what is saved, and what reaches you outside the app. SDK 33: no Health Connect. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class ActiveWorkoutTest {

    @get:Rule
    val t = TestDb()

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var file: File
    private var clock = 0L

    @Before
    fun setUp() {
        file = File(Files.createTempDirectory("agni-session").toFile(), "session.json")
        clock = millisAt(t.today.toEpochDay(), 10)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @After
    fun tearDown() = scope.cancel()

    private val saver get() = SessionSaver(t.db, HealthConnectManager(app), t.engine)

    /** A new instance is what the app has after its process was killed: only the file and the database. */
    private fun process(): ActiveWorkout = ActiveWorkout(
        SessionStore(file), t.db, flowOf(WeightUnit.LB), saver, WorkoutAlerts(app), scope, now = { clock },
    ).also { runBlocking { it.awaitSave() } }

    private fun ActiveWorkout.begin(workout: com.akash.agni.data.Workout = Plan.lowerCore) = runBlocking { open(workout) }

    private val ActiveWorkout.s: Session get() = session.value!!

    private fun ActiveWorkout.await() = runBlocking { awaitSave() }

    /** Past the bike warm-up, at the warm-up set of the goblet squat. */
    private fun ActiveWorkout.toSquats() {
        begin()
        completeSet()
    }

    private fun rows(): List<WorkoutSession> = runBlocking {
        t.db.workouts().sessionsOnce(t.daysAgo(3), t.daysAgo(-3))
    }

    private fun setRows(exerciseId: String) = runBlocking { t.db.workouts().recentSets(exerciseId) }

    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val ongoing: Notification? get() = notifications.getNotification(WorkoutAlerts.ID_ONGOING)
    private val alert: Notification? get() = notifications.getNotification(WorkoutAlerts.ID_ALERT)
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun Notification.buttons() = actions.map { it.title.toString() }

    // ---------- surviving ----------

    @Test
    fun aKilledAppContinuesWhereItWasInEveryPhase() {
        var app = process()
        fun killAndCompare() {
            val before = app.s
            app = process()
            assertEquals(before, app.s)
        }
        app.begin()
        killAndCompare() // cardio timer
        app.completeSet()
        killAndCompare() // rep set
        app.completeSet()
        assertEquals(Phase.REST, app.s.phase)
        killAndCompare() // rest
        app.togglePause()
        killAndCompare() // paused
        app.togglePause()
        app.skipRest()
        app.addReps(3)
        killAndCompare() // edited reps
        assertEquals(13, app.s.reps)
    }

    @Test
    fun openingTheSameWorkoutAgainResumesIt() {
        val a = process()
        a.toSquats()
        a.completeSet()
        val before = a.s
        clock += 60_000
        assertEquals(ActiveWorkout.Opened.Running(before.startedAt), a.begin())
        assertEquals(before, a.s)
    }

    @Test
    fun anotherWorkoutDoesNotReplaceLoggedSets() {
        val a = process()
        a.toSquats()
        a.completeSet() // the warm-up set only: nothing that counts yet
        clock += 1000
        assertTrue(a.begin(Plan.inclineWalk) is ActiveWorkout.Opened.Running)
        a.discard()

        clock += 1000
        a.toSquats()
        a.completeSet()
        a.skipRest()
        a.completeSet()
        assertEquals(ActiveWorkout.Opened.Busy(Plan.lowerCore.title, saveFailed = false), a.begin(Plan.inclineWalk))
        assertEquals(2, a.s.sets.size)
    }

    @Test
    fun aRunningWalkIsNotThrownAwayForAnotherWorkout() {
        val a = process()
        assertTrue(a.begin(Plan.inclineWalk) is ActiveWorkout.Opened.Running)
        clock += 29 * 60_000L
        assertEquals(ActiveWorkout.Opened.Busy(Plan.inclineWalk.title, saveFailed = false), a.begin(Plan.lowerCore))
    }

    // ---------- with the watch ----------

    private val sent = mutableListOf<LiveState>()
    private lateinit var ended: EndedWorkouts

    private fun linked(): ActiveWorkout {
        ended = EndedWorkouts(File(file.parentFile, "ended.txt"))
        return ActiveWorkout(
            SessionStore(file), t.db, flowOf(WeightUnit.LB), saver, WorkoutAlerts(app), scope, now = { clock },
            ended = ended, publish = { sent += it },
        ).also { runBlocking { it.awaitSave() } }
    }

    /** What the watch sends after [change] to the state it has. */
    private fun watch(s: Session, change: (Session) -> Session) =
        LiveState(Device.WATCH, LiveSync.stamp(s, change(s), auto = false))

    private fun ActiveWorkout.take(state: LiveState) = runBlocking { receive(state) }

    @Test
    fun everyChangeGoesToTheWatchOnce() {
        val a = linked()
        a.begin()
        a.completeSet()
        clock += 1_000
        a.tick() // nothing happens in a rep set
        assertEquals(listOf(1, 2), sent.map { it.session.rev })
        assertEquals(a.s, sent.last().session)
    }

    @Test
    fun aSetLoggedOnTheWatchShowsHereAndIsNotSentBack() {
        val a = linked()
        a.toSquats()
        sent.clear()
        val state = watch(a.s) { SessionEngine.completeSet(it, clock) }
        assertFalse(a.take(state))
        assertEquals(state.session, a.s)
        assertTrue(a.following.value)
        assertTrue(sent.isEmpty())
        a.skipRest()
        assertFalse(a.following.value)
        assertEquals(state.session.rev + 1, sent.single().session.rev)
        assertFalse("an old copy", a.take(state) || a.s == state.session)
    }

    @Test
    fun aWorkoutStartedOnTheWatchRunsHereAndSurvivesAKill() {
        val fresh = SessionEngine.start(Plan.lowerCore, "lower_core", clock) { SetStart(weightKg = 10.0) }
        val state = LiveState(Device.WATCH, LiveSync.stamp(null, fresh, auto = false))
        val a = linked()
        assertTrue(a.take(state))
        assertFalse(a.take(state))
        assertEquals(state.session, linked().s)
        assertNotNull(alarms.singleOrNull())
    }

    @Test
    fun endingOnTheWatchSavesOnceAndAnOldCopyDoesNotBringItBack() {
        val a = linked()
        a.toSquats()
        a.completeSet()
        a.skipRest()
        a.completeSet()
        val old = LiveState(Device.WATCH, a.s)
        clock += 60_000
        a.take(watch(a.s) { SessionEngine.finish(it, clock) })
        a.await()
        assertNull(a.session.value)
        assertEquals(1, rows().size)
        assertFalse(a.take(old))
        assertNull(a.session.value)
    }

    @Test
    fun discardingOnOneSideSavesNothing() {
        val a = linked()
        a.toSquats()
        val before = a.s
        a.discard()
        assertTrue(sent.last().discarded && sent.last().session.rev > before.rev)
        clock += 1_000
        a.toSquats()
        a.take(watch(a.s) { it }.let { it.copy(session = it.session.copy(rev = it.session.rev + 1), discarded = true) })
        assertNull(a.session.value)
        assertEquals(0, rows().size)
    }

    // ---------- saving ----------

    @Test
    fun aFailureBetweenSessionAndSetsLeavesNothingAndKeepsTheWorkout() {
        val a = process()
        a.toSquats()
        a.completeSet()
        a.skipRest()
        a.completeSet()
        val sql = t.db.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER no_sets BEFORE INSERT ON set_logs BEGIN SELECT RAISE(ABORT, 'disk full'); END")

        a.finish()
        a.await()
        assertEquals(emptyList<WorkoutSession>(), rows())
        assertTrue(a.finished.value!!.failed)
        assertEquals(Phase.DONE, a.s.phase)

        sql.execSQL("DROP TRIGGER no_sets")
        val b = process() // the next start of the app saves it
        b.await()
        assertEquals(2, runBlocking { t.db.workouts().setCount(rows().single().id) })
        assertNull(b.session.value)
        assertFalse(file.exists())
    }

    @Test
    fun savingTheSameStartTwiceAddsNothing() = runBlocking {
        val start = Instant.ofEpochMilli(clock)
        val end = Instant.ofEpochMilli(clock + 600_000)
        val sets = listOf(setLog("goblet_squat", 0, 10, 10.0))
        val first = saver.save(Plan.lowerCore, start, end, sets, completed = true, avgHr = 120)
        val again = saver.save(Plan.lowerCore, start, end, sets + sets, completed = true)
        assertEquals(first.id, again.id)
        assertEquals(120, again.avgHr)
        assertEquals(1, rows().size)
        assertEquals(1, t.db.workouts().setCount(first.id))
    }

    @Test
    fun finishingEarlySavesWhatWasDoneWithTheWarmUpAsSetZero() {
        val a = process()
        a.toSquats()
        a.completeSet()
        a.skipRest()
        clock += 60_000
        a.completeSet()
        a.finish()
        a.await()
        val row = rows().single()
        assertFalse(row.completed)
        assertEquals(t.today.toEpochDay(), row.day)
        assertEquals(listOf(0, 1), setRows("goblet_squat").map { it.setIndex }.sorted())
        assertEquals(1, a.finished.value!!.summary!!.sets)
    }

    @Test
    fun finishingWithNothingDoneSavesNothing() {
        val a = process()
        a.begin()
        a.finish()
        a.await()
        assertNull(a.session.value)
        assertTrue(a.finished.value!!.nothing)
        assertEquals(emptyList<WorkoutSession>(), rows())
        assertFalse(file.exists())
    }

    @Test
    fun partOfAWalkIsSaved() {
        val a = process()
        a.begin(Plan.inclineWalk)
        clock += 29 * 60_000
        a.finish()
        a.await()
        assertTrue(rows().single().completed)
        assertEquals(29 * 60, setRows("incline_walk").single().seconds)
    }

    @Test
    fun aWorkoutOlderThanTwelveHoursIsSavedOnTheDayItStarted() {
        clock = millisAt(t.daysAgo(1), 23, 50)
        val a = process()
        a.toSquats()
        a.completeSet()
        a.skipRest()
        clock = millisAt(t.today.toEpochDay(), 0, 10)
        a.completeSet()
        clock += 13 * 3_600_000L
        val b = process()
        b.await()
        assertNull(b.session.value)
        assertEquals(t.daysAgo(1), rows().single().day)
        assertEquals(t.daysAgo(1), setRows("goblet_squat").first().day)
        assertFalse(file.exists())
    }

    @Test
    fun aStoredWorkoutThatCannotBeResumedStillHasItsSetsSaved() {
        val a = process()
        a.toSquats()
        a.completeSet()
        a.skipRest()
        a.completeSet()
        file.writeText(SessionCodec.encode(a.s).replace("\"dead_bug\"", "\"gone_exercise\""))
        val b = process()
        b.await()
        assertNull(b.session.value)
        assertEquals(2, runBlocking { t.db.workouts().setCount(rows().single().id) })
        assertFalse(file.exists())
    }

    @Test
    fun leavingTheScreenDuringASaveDoesNotStopIt() {
        val a = process()
        a.toSquats()
        a.completeSet()
        a.skipRest()

        val screen = ViewModelStore()
        val vm = viewModel(screen, a, SavedStateHandle())
        idleUntil { vm.state.value.session != null }
        vm.completeSet()

        val held = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        scope.launch {
            t.db.withTransaction {
                held.complete(Unit)
                release.await()
            }
        }
        runBlocking { held.await() }
        vm.finish() // the save now waits for the database
        screen.clear() // and the screen is gone
        assertEquals(Phase.DONE, a.s.phase)
        assertTrue(file.exists())
        release.complete(Unit)
        a.await()
        assertEquals(1, rows().size)
        assertFalse(file.exists())
    }

    // ---------- the screen ----------

    private fun viewModel(owner: ViewModelStore, active: ActiveWorkout, saved: SavedStateHandle): PlayerViewModel =
        ViewModelProvider(
            owner,
            viewModelFactory {
                initializer {
                    PlayerViewModel(active, t.db, saved, flowOf(WeightUnit.LB), { null }, "lower_core", now = { clock })
                }
            },
        )[PlayerViewModel::class.java]

    private fun idleUntil(done: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        throw AssertionError("never happened")
    }

    @Test
    fun theScreenStartsAWorkoutAndCountsDownFromTheClock() {
        val a = process()
        val vm = viewModel(ViewModelStore(), a, SavedStateHandle())
        idleUntil { vm.state.value.session != null }
        assertEquals(300, vm.state.value.secondsLeft)
        clock += 100_000
        vm.tick()
        assertEquals(200, vm.state.value.secondsLeft)
    }

    @Test
    fun aRestoredScreenOfAWorkoutThatIsOverDoesNotStartAnotherOne() {
        val a = process()
        val vm = viewModel(ViewModelStore(), a, SavedStateHandle(mapOf("startedAt" to clock - 1000)))
        idleUntil { vm.state.value.gone }
        assertNull(a.session.value)
    }

    // ---------- weights and reps ----------

    @Test
    fun theWeightAndTheRepsOfEachSetComeFromLastTime() {
        val last = t.daysAgo(3)
        val twenty = WeightUnit.LB.toKg(20.0)
        t.add(
            setLog("goblet_squat", last, 10, WeightUnit.LB.toKg(45.0), setIndex = 0),
            setLog("goblet_squat", last, 14, twenty, setIndex = 1),
            setLog("goblet_squat", last, 13, twenty, setIndex = 2),
            setLog("goblet_squat", last, 12, twenty, setIndex = 3),
            setLog("leg_press", last, 15, WeightUnit.LB.toKg(180.0), setIndex = 1),
        )
        val a = process()
        a.toSquats()
        assertEquals(10.0, WeightUnit.LB.fromKg(a.s.weightKg), 1e-6) // warm-up: half
        val done = (1..3).map {
            a.completeSet()
            a.skipRest()
            assertEquals(20.0, WeightUnit.LB.fromKg(a.s.weightKg), 1e-6)
            a.s.reps
        }
        assertEquals(listOf(14, 13, 12), done)

        runBlocking { a.swap("leg_press") }
        assertEquals("leg_press", a.s.shownBlock.exerciseId)
        assertEquals(180.0, WeightUnit.LB.fromKg(a.s.weightKg), 1e-6)
    }

    // ---------- alarm and notification ----------

    @Test
    fun theAlarmFollowsTheTimer() {
        val a = process()
        a.begin()
        assertEquals(clock + 300_000, alarms.single().triggerAtTime)
        a.completeSet() // a rep set has no timer
        assertTrue(alarms.isEmpty())
        a.completeSet()
        assertEquals(clock + 30_000, alarms.single().triggerAtTime)
        a.addRest(15)
        assertEquals(clock + 45_000, alarms.single().triggerAtTime)
        a.togglePause()
        assertTrue(alarms.isEmpty())
        clock += 5_000
        a.togglePause()
        assertEquals(clock + 45_000, alarms.single().triggerAtTime)
        a.skipRest()
        assertTrue(alarms.isEmpty())
        a.completeSet()
        a.finish()
        assertTrue(alarms.isEmpty())
        a.await()
    }

    @Test
    fun theAlarmEndsTheRestAndAlertsOnceWhenTheAppIsNotVisible() {
        val a = process()
        a.toSquats()
        a.completeSet()
        a.setVisible(false)
        clock += 30_000
        WorkoutReceiver.dispatch(a, WorkoutReceiver.ALARM)
        assertEquals(Phase.WORK, a.s.phase)
        assertEquals("Rest is over", alert!!.title())
        assertEquals(WorkoutAlerts.CHANNEL_REST, alert!!.channelId)
        a.setVisible(true)
        assertNull(alert)
    }

    @Test
    fun aVisibleAppGetsNoAlertNotification() {
        val a = process()
        a.setVisible(true)
        a.toSquats()
        a.completeSet()
        clock += 30_000
        a.tick()
        assertEquals(Phase.WORK, a.s.phase)
        assertNull(alert)
        assertNull(ongoing)
    }

    @Test
    fun theNotificationShowsTheExerciseTheSetAndTheCountdown() {
        val a = process()
        a.setVisible(true)
        a.toSquats()
        a.completeSet()
        a.setVisible(false)
        val rest = ongoing!!
        assertEquals("Goblet squat", rest.title())
        assertEquals("Rest · Set 1 of 3 · 10 reps", rest.text())
        assertTrue(rest.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(rest.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(clock + 30_000, rest.`when`)
        assertEquals(listOf("Skip rest", "+15 s"), rest.buttons())
        assertEquals(WorkoutAlerts.CHANNEL_WORKOUT, rest.channelId)

        WorkoutReceiver.dispatch(a, WorkoutReceiver.SKIP_REST)
        assertEquals(listOf("Done set"), ongoing!!.buttons())
        WorkoutReceiver.dispatch(a, WorkoutReceiver.DONE_SET)
        assertNotNull(a.s.sets.singleOrNull { it.setIndex == 1 })

        a.discard()
        assertNull(ongoing)
        assertTrue(alarms.isEmpty())
        assertFalse(file.exists())
    }
}

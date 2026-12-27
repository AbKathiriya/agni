package com.akash.agni.sync

import com.akash.agni.data.Plan
import com.akash.agni.player.Cue
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.sync.LiveSync.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Two devices that show one workout. */
class LiveSyncTest {
    private val t0 = 1_700_000_000_000L

    /** One device: its workout, what it sent last, and the workouts that ended on it. */
    private inner class Side(val device: Device) {
        var session: Session? = null
        var sent: LiveState? = null
        val ended = mutableSetOf<Long>()
        val saved = mutableListOf<Session>()

        private fun set(new: Session, auto: Boolean) {
            val old = session
            val s = LiveSync.stamp(old, new, auto)
            session = s
            if (old == null || !LiveSync.same(old, s)) sent = LiveState(device, s)
            if (s.phase == Phase.DONE) end(s)
        }

        private fun end(s: Session) {
            saved += s
            ended += s.startedAt
            session = null
        }

        fun start(at: Long, plan: com.akash.agni.data.Workout = Plan.lowerCore) =
            set(SessionEngine.start(plan, plan.id, at) { SetStart(weightKg = 10.0) }, false)

        fun act(change: (Session) -> Session) = set(change(session!!), false)

        fun tick(now: Long): List<Cue> {
            val step = SessionEngine.advance(session ?: return emptyList(), now)
            set(step.session, true)
            return step.cues
        }

        fun discard() {
            val s = session!!
            sent = LiveState(device, s.copy(rev = s.rev + 1), discarded = true)
            ended += s.startedAt
            session = null
        }

        /** Through JSON, as over the air. */
        fun receive(other: Side, now: Long): Decision {
            val r = LiveSync.decode(LiveSync.encode(other.sent!!))!!
            val d = LiveSync.decide(session, r, now) { it in ended }
            when (d) {
                Decision.KEEP -> Unit
                Decision.DROP -> { ended += r.session.startedAt; session = null }
                Decision.REPLACE -> { end(SessionEngine.finish(session!!, now)); session = r.session }
                Decision.TAKE -> {
                    session = LiveSync.adopt(session, r.session)
                    if (r.session.phase == Phase.DONE) end(r.session)
                }
            }
            return d
        }
    }

    private val phone = Side(Device.PHONE)
    private val watch = Side(Device.WATCH)

    private fun left(s: Side, now: Long) = SessionEngine.secondsLeft(s.session!!, now)

    @Test
    fun aStartOnThePhoneShowsOnTheWatchWithTheSameTimer() {
        phone.start(t0)
        assertEquals(Decision.TAKE, watch.receive(phone, t0 + 800))
        assertEquals(phone.session, watch.session)
        assertEquals(left(phone, t0 + 100_000), left(watch, t0 + 100_000))
        assertEquals("the answer changes nothing", Decision.KEEP, phone.receive(Side(Device.WATCH).also { it.sent = LiveState(Device.WATCH, watch.session!!) }, t0 + 900))
    }

    @Test
    fun setsCanBeLoggedOnEitherDevice() {
        watch.start(t0)
        phone.receive(watch, t0)
        phone.act { SessionEngine.completeSet(it, t0 + 60_000) } // the bike
        assertEquals(Decision.TAKE, watch.receive(phone, t0 + 60_500))
        watch.act { SessionEngine.completeSet(it, t0 + 90_000) }
        assertEquals(Decision.TAKE, phone.receive(watch, t0 + 90_500))
        assertEquals(watch.session, phone.session)
        assertEquals(2, phone.session!!.sets.size)
        // A late copy of the older state is not taken back.
        assertEquals(Decision.KEEP, watch.receive(phone, t0 + 91_000))
    }

    @Test
    fun bothMoveOnWhenARestEndsWithoutAnyMessage() {
        phone.start(t0)
        phone.act { SessionEngine.completeSet(it, t0 + 60_000) }
        phone.act { SessionEngine.completeSet(it, t0 + 70_000) }
        watch.receive(phone, t0 + 70_300)
        assertEquals(Phase.REST, watch.session!!.phase)
        val end = watch.session!!.phaseEndsAt!!
        phone.tick(end + 100)
        watch.tick(end + 40)
        assertEquals(Phase.WORK, watch.session!!.phase)
        assertTrue(LiveSync.same(phone.session!!, watch.session!!))
        assertEquals(Decision.KEEP, phone.receive(watch, end + 200))
        assertEquals(Decision.KEEP, watch.receive(phone, end + 200))
    }

    @Test
    fun aPhoneThatSleptThroughATimerFollowsTheWatch() {
        val plank = Plan.lowerCore.copy(blocks = Plan.lowerCore.blocks.filter { it.exerciseId == "plank" })
        phone.start(t0, plank)
        watch.receive(phone, t0)
        watch.tick(t0 + 30_000)
        val rested = watch.session!!.phaseEndsAt!!
        watch.tick(rested)
        // The phone wakes up 25 s late: alone it would wait, paused, before the second plank.
        phone.tick(rested + 25_000)
        assertTrue(phone.session!!.isPaused)
        assertEquals(Decision.TAKE, phone.receive(watch, rested + 25_100))
        assertFalse(phone.session!!.isPaused)
        assertEquals(left(watch, rested + 26_000), left(phone, rested + 26_000))
        assertEquals(Decision.KEEP, watch.receive(phone, rested + 25_200))
    }

    @Test
    fun aPauseHoldsBothTimers() {
        phone.start(t0)
        watch.receive(phone, t0)
        phone.act { SessionEngine.togglePause(it, t0 + 10_000) }
        watch.receive(phone, t0 + 10_200)
        assertTrue(watch.session!!.isPaused)
        assertEquals(left(phone, t0 + 50_000), left(watch, t0 + 50_000))
        watch.act { SessionEngine.togglePause(it, t0 + 60_000) }
        phone.receive(watch, t0 + 60_200)
        assertEquals(290, left(phone, t0 + 60_000))
    }

    @Test
    fun cuesOfTheSameTimerAreNotGivenTwice() {
        phone.start(t0)
        watch.receive(phone, t0)
        val end = watch.session!!.phaseEndsAt!!
        assertTrue(watch.tick(end - 2_000).isNotEmpty())
        phone.act { SessionEngine.rateLast(SessionEngine.setReps(it, 9), null) }
        assertEquals(Decision.TAKE, watch.receive(phone, end - 1_950))
        assertTrue(watch.tick(end - 1_900).isEmpty())
    }

    @Test
    fun endingOnOneEndsTheOther() {
        phone.start(t0)
        phone.act { SessionEngine.completeSet(it, t0 + 60_000) }
        watch.receive(phone, t0 + 60_000)
        val old = Side(Device.WATCH).also { it.sent = LiveState(Device.WATCH, watch.session!!) }
        watch.act { SessionEngine.finish(it, t0 + 100_000) }
        assertEquals(Decision.TAKE, phone.receive(watch, t0 + 100_300))
        assertEquals(1, phone.saved.single().sets.size)
        // An older copy that comes late must not start it again.
        assertEquals(Decision.KEEP, phone.receive(old, t0 + 101_000))
        assertNull(phone.session)
    }

    @Test
    fun aDiscardedWorkoutIsSavedNowhere() {
        watch.start(t0)
        phone.receive(watch, t0)
        phone.discard()
        assertEquals(Decision.DROP, watch.receive(phone, t0 + 1_000))
        assertNull(watch.session)
        assertTrue(watch.saved.isEmpty() && phone.saved.isEmpty())
    }

    @Test
    fun theWorkoutStartedLastGoesOnAndTheOtherIsSaved() {
        phone.start(t0)
        phone.act { SessionEngine.completeSet(it, t0 + 120_000) }
        watch.start(t0 + 200_000, Plan.upperConditioning)
        assertEquals(Decision.KEEP, watch.receive(phone, t0 + 201_000))
        assertEquals(Decision.REPLACE, phone.receive(watch, t0 + 201_000))
        assertEquals(1, phone.saved.single().sets.size)
        assertEquals("upper_cond", phone.session!!.planValue)
    }

    @Test
    fun aForgottenOldWorkoutIsNotTakenOver() {
        watch.start(t0)
        assertEquals(Decision.KEEP, phone.receive(watch, t0 + LiveSync.OLD_AFTER_MS + 1))
    }

    @Test
    fun aBrokenOrNewerStateIsIgnored() {
        phone.start(t0)
        val json = LiveSync.encode(phone.sent!!)
        assertNull(LiveSync.decode(json.replace("goblet_squat", "gone_exercise")))
        assertNull(LiveSync.decode("{"))
        assertNull(Pulse.decode("abc".toByteArray()))
        assertEquals(Pulse(128), Pulse.decode(Pulse(128).encode()))
    }

    @Test
    fun endedWorkoutsAreRememberedOverARestart() {
        val file = File(Files.createTempDirectory("agni").toFile(), "ended.txt")
        (1L..25L).forEach { EndedWorkouts(file).add(it) }
        val again = EndedWorkouts(file)
        assertTrue(25L in again && 6L in again)
        assertFalse(5L in again)
    }
}

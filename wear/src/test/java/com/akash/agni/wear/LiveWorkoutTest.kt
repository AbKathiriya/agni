package com.akash.agni.wear

import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SetStart
import com.akash.agni.sync.WearCodec
import com.akash.agni.wear.sync.Outbox
import com.akash.agni.wear.workout.LiveWorkout
import com.akash.agni.wear.workout.Meta
import com.akash.agni.wear.workout.Recovery
import com.akash.agni.wear.workout.SessionVault
import com.akash.agni.wear.workout.Totals
import com.akash.agni.wear.workout.handOver
import com.akash.agni.wear.workout.recover
import com.akash.agni.wear.workout.saveInterrupted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A kill at any step of a workout must lose no set. Each "restart" uses new objects on the same files. */
class LiveWorkoutTest {

    @get:Rule
    val dir = TemporaryFolder()

    private val t0 = 1_700_000_000_000L
    private fun vault() = SessionVault(dir.root)
    private fun outbox() = Outbox(File(dir.root, "outbox"))
    private fun restart() = recover(vault(), outbox(), WeightUnit.LB)

    private fun sent() = outbox().entries().map { WearCodec.decodeSession(it.json)!! }

    private fun start(): LiveWorkout {
        val session = SessionEngine.start(Plan.lowerCore, "lower_core", t0) { SetStart(weightKg = 10.0) }
        return LiveWorkout(vault(), session, Meta(t0, WeightUnit.LB, emptyMap()), t0)
    }

    /** Warm-up bike, then the light set and one real set of squats. */
    private fun LiveWorkout.someSets(): Session {
        var at = t0 + 300_000
        apply(SessionEngine.advance(session, at).session, at)
        repeat(2) {
            at += 60_000
            apply(SessionEngine.completeSet(session, at), at)
            apply(SessionEngine.skipRest(session, at), at)
        }
        return session
    }

    @Test
    fun aRestartOffersTheWorkoutWithEverySetAndTheHeartTotals() {
        val live = start()
        live.heartRate(100, t0 + 1_000)
        live.heartRate(140, t0 + 20_000)
        live.calories(50.0, t0 + 20_000)
        val session = live.someSets()
        val found = restart() as Recovery.Interrupted
        assertEquals(session, found.session)
        assertEquals(3, found.session.sets.size)
        assertEquals(120, found.meta.totals.avgHr)
        assertEquals(140, found.meta.totals.maxHr)
        assertEquals(50.0, found.meta.totals.kcal!!, 0.0)
    }

    @Test
    fun heartTotalsAreWrittenAtMostEvery15Seconds() {
        val live = start()
        live.heartRate(100, t0 + 1_000)
        assertEquals(0, vault().loadMeta(t0)!!.totals.hrCount)
        live.heartRate(120, t0 + 16_000)
        assertEquals(2, vault().loadMeta(t0)!!.totals.hrCount)
    }

    @Test
    fun saveAfterARestartPutsItInTheOutboxAndForgetsTheSession() {
        start().someSets()
        val found = restart() as Recovery.Interrupted
        assertTrue(saveInterrupted(found, vault(), outbox(), t0 + 500_000))
        assertEquals(3, sent().single().sets.size)
        assertEquals(Recovery.None, restart())
    }

    @Test
    fun killedAfterTheLastSetButBeforeTheOutboxStillSendsIt() {
        val live = start()
        live.someSets()
        live.apply(SessionEngine.finish(live.session, t0 + 500_000), t0 + 500_000)
        assertEquals(Recovery.None, restart())
        assertEquals(t0 + 500_000, sent().single().endedAt)
    }

    @Test
    fun killedBetweenTheOutboxAndTheClearSendsOneCopy() {
        val live = start()
        live.someSets()
        live.apply(SessionEngine.finish(live.session, t0 + 500_000), t0 + 500_000)
        outbox().add(t0, "half done")
        handOver(live.session, live.meta, vault(), outbox())
        restart()
        assertEquals(1, sent().size)
    }

    @Test
    fun aSessionThatCannotBeResumedStillSendsItsSets() {
        start().someSets()
        val file = File(dir.root, "session.json")
        file.writeText(file.readText().replace("goblet_squat", "gone_exercise"))
        assertEquals(Recovery.None, restart())
        assertEquals(3, sent().single().sets.size)
        assertNull(vault().store.loadRaw())
    }

    @Test
    fun aBrokenSessionFileIsNotAWorkout() {
        File(dir.root, "session.json").writeText("{")
        assertEquals(Recovery.None, restart())
        assertTrue(sent().isEmpty())
    }

    @Test
    fun caloriesAddUpOverTwoExercises() {
        val totals = Totals().calories(80.0).newExercise().calories(30.0)
        assertEquals(110.0, totals.kcal!!, 0.0)
        assertNull(Totals().kcal)
        assertNull(Totals().heartRate(0).avgHr)
    }
}

package com.akash.agni.player

import com.akash.agni.data.Block
import com.akash.agni.data.Intervals
import com.akash.agni.data.Kind
import com.akash.agni.data.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 2,000 random workouts with random buttons, sleeps, clock jumps and a restart after every step. */
class SessionRandomTest {

    private fun block(r: Random): Block {
        val restSec = listOf(0, 0, 10, 45, 75).random(r)
        return when (r.nextInt(3)) {
            0 -> Block(
                "goblet_squat", sets = r.nextInt(1, 4), repsMin = 8, repsMax = 12, restSec = restSec,
                warmupSet = r.nextBoolean(), swaps = listOf("leg_press", "glute_bridge"),
            )
            1 -> Block(
                "plank", Kind.TIMED, sets = r.nextInt(1, 4), seconds = r.nextInt(1, 40), perSide = r.nextBoolean(),
                restSec = restSec, swaps = listOf("side_plank"),
            )
            else -> Block(
                "long_walk", Kind.CARDIO, sets = 1, seconds = r.nextInt(1, 900), restSec = restSec,
                intervals = if (r.nextBoolean()) Intervals(r.nextInt(5, 30), r.nextInt(5, 60)) else null,
                swaps = listOf("incline_walk"),
            )
        }
    }

    private fun sleep(r: Random): Long = when (r.nextInt(20)) {
        0 -> -r.nextLong(0, sec(4000))
        1 -> r.nextLong(sec(60), sec(1500))
        2, 3, 4 -> r.nextLong(sec(5), sec(80))
        else -> r.nextLong(0, 1500)
    }

    @Test fun randomWorkoutsKeepTheirPromises() {
        repeat(2000) { seed -> play(seed) }
    }

    private fun play(seed: Int) {
        val r = Random(seed)
        val blocks = List(r.nextInt(1, 6)) { block(r) }
        val cardioOnly = blocks.all { it.kind == Kind.CARDIO }
        var now = T0
        var s = SessionEngine.start(Workout("w", "W", 1, 1, blocks, cardioOnly), "lower_core", now, starts)
        var restored = s
        // Cues heard in the timer that is running now.
        val heard = mutableListOf<Cue>()
        var timer: Any? = null

        repeat(100) { turn ->
            val at = "seed $seed turn $turn"
            now += sleep(r)
            val action = r.nextInt(30)
            val a = r.nextInt(100)
            val act: (Session) -> Session = { x ->
                when (action) {
                    0, 1, 2, 3 -> SessionEngine.completeSet(x, now, if (a < 50) a % 6 else null)
                    4 -> SessionEngine.skipRest(x, now)
                    5 -> SessionEngine.togglePause(x, now)
                    6 -> SessionEngine.addRest(x, a - 40, now)
                    7 -> if (a < 30) SessionEngine.skipExercise(x, now) else x
                    8 -> if (a < 30) SessionEngine.previousExercise(x, now) else x
                    9 -> SessionEngine.swapExercise(x, x.shownBlock.swaps.firstOrNull() ?: "none", starts, now)
                    10 -> if (a < 30) SessionEngine.undoLastSet(x, now) else x
                    11 -> SessionEngine.setReps(x, a - 5)
                    12 -> SessionEngine.setWeight(x, a.toDouble())
                    13 -> SessionEngine.rateLast(x, a % 6)
                    14 -> if (a < 5) SessionEngine.finish(x, now) else x
                    else -> x
                }
            }
            s = act(s)
            restored = act(restored)
            // Undo and going back start a timer again, so its cues are due again.
            if (action == 8 || action == 10 || action == 7) timer = null

            val step = SessionEngine.advance(s, now)
            s = step.session
            val again = SessionEngine.advance(restored, now)
            assertEquals(at, step.cues, again.cues)
            assertEquals(at, s, again.session)
            val text = SessionCodec.encode(again.session)
            restored = SessionCodec.decode(text)!!
            assertEquals(at, s, restored)
            assertEquals("$at: advance twice", emptyList<Cue>(), SessionEngine.advance(s, now).cues)

            val key = listOf(s.blockIndex, s.set, s.phase)
            if (key != timer) {
                heard.clear()
                timer = key
                // The step that changed the timer may also carry the end of the one before.
                heard += step.cues.filter { it != Cue.WORK_END && it != Cue.REST_END }
            } else {
                heard += step.cues
            }
            assertTrue("$at: switch twice $heard", heard.count { it == Cue.SWITCH_SIDES } <= 1)
            assertTrue("$at: half twice $heard", heard.count { it == Cue.HALF_REST } <= 1)
            if (s.phase != Phase.REST && s.block.intervals != null) {
                val i = s.block.intervals!!
                assertTrue("$at: hard twice", heard.count { it == Cue.HARD } <= i.rounds(s.block.seconds))
                assertTrue("$at: easy twice", heard.count { it == Cue.EASY } <= i.rounds(s.block.seconds))
            }

            assertTrue(at, s.blockIndex in s.blocks.indices && s.nextBlockIndex in s.blocks.indices)
            assertTrue(at, s.set in 0..s.block.sets)
            assertTrue(at, s.sets.all { it.setIndex in 0..s.blocks[it.blockIndex].sets })
            assertEquals(at, s.sets.size, s.sets.map { it.blockIndex to it.setIndex }.distinct().size)
            assertTrue(at, SessionEngine.secondsLeft(s, now) in 0..s.phaseTotalSec)
            assertTrue(at, SessionEngine.elapsedSec(s, now) >= 0)
            assertTrue(at, SessionEngine.partSecondsLeft(s, now) >= 0)
            assertEquals(at, s.phase == Phase.DONE, s.endedAt != null)
            SessionEngine.nextCueAt(s, now)?.let { assertTrue("$at: alarm in the past", it > now) }
        }
    }
}

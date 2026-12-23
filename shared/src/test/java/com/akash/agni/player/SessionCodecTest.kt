package com.akash.agni.player

import com.akash.agni.sync.WatchPlan
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WatchSet
import com.akash.agni.sync.WearCodec
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SessionCodecTest {

    private fun running(): Session {
        var s = begin(warmupCardio, squat, plank, bike)
        s = SessionEngine.completeSet(s, T0 + sec(100))
        s = SessionEngine.completeSet(s, T0 + sec(120), rir = 3)
        return SessionEngine.togglePause(s, T0 + sec(125))
    }

    @Test fun roundTripIsEqual() {
        val s = running()
        assertEquals(s, SessionCodec.decode(SessionCodec.encode(s)))
        val done = SessionEngine.finish(s, T0 + sec(200))
        assertEquals(done, SessionCodec.decode(SessionCodec.encode(done)))
    }

    @Test fun unknownFieldsAreIgnored() {
        val s = running()
        val o = JSONObject(SessionCodec.encode(s)).put("later", "x")
        o.getJSONArray("blocks").getJSONObject(0).put("tempo", 3)
        assertEquals(s, SessionCodec.decode(o.toString()))
    }

    @Test fun brokenTextGivesNull() {
        for (text in listOf("", "{", "[]", "{}", "{\"v\":1}", SessionCodec.encode(running()).dropLast(5))) {
            assertNull(SessionCodec.decode(text))
            assertNull(SessionCodec.salvageSets(text))
        }
    }

    @Test fun unknownExerciseCannotResumeButSetsCanBeSaved() {
        val s = running()
        val o = JSONObject(SessionCodec.encode(s))
        o.getJSONArray("blocks").getJSONObject(3).put("ex", "exercise_from_the_future")
        assertNull(SessionCodec.decode(o.toString()))
        val (header, sets) = SessionCodec.salvageSets(o.toString())!!
        assertEquals("lower_core", header.planValue)
        assertEquals(T0, header.startedAt)
        assertEquals(s.sets, sets)
    }

    @Test fun watchFieldsRoundTrip() {
        val plan = WatchPlan(1, "lower_core", "LB", false, emptyMap(), 2, listOf(squat, bike), 8000, 1900)
        assertEquals(plan, WearCodec.decodePlan(WearCodec.encode(plan)))
        val session = WatchSession(
            "lower_core", 1, 2, 90, null, null, listOf(WatchSet("plank", 1, 0, 0.0, 30, 2)), "Short day", listOf(plank),
        )
        assertEquals(session, WearCodec.decodeSession(WearCodec.encode(session)))
    }

    @Test fun oldPayloadsDecodeWithoutTheNewFields() {
        val plan = WearCodec.decodePlan("""{"v":1,"day":5,"plan":"rest","unit":"KG","done":true,"sentAt":9,"hints":{}}""")!!
        assertNull(plan.blocks)
        assertNull(plan.stepGoal)
        assertNull(plan.calorieTarget)
        val s = WearCodec.decodeSession("""{"v":1,"plan":"rest","start":1,"end":2,"sets":[{"ex":"plank","i":1,"reps":0,"kg":0,"sec":30}]}""")!!
        assertNull(s.sets.single().rir)
        assertNull(s.title)
        assertNull(s.blocks)
    }

    @Test fun blocksFromANewerBuildDoNotLoseTheSets() {
        val session = WatchSession("lower_core", 1, 2, null, null, null, listOf(WatchSet("plank", 1, 0, 0.0, 30)), blocks = listOf(plank))
        val o = JSONObject(WearCodec.encode(session))
        o.getJSONArray("blocks").getJSONObject(0).put("ex", "new_move")
        val decoded = WearCodec.decodeSession(o.toString())!!
        assertNull(decoded.blocks)
        assertEquals(1, decoded.sets.size)
    }

    /** The installed builds read by key and skip the rest: every key they need is still there, with its type. */
    @Test fun newPayloadsStillHaveEverythingTheOldDecoderReads() {
        val plan = JSONObject(WearCodec.encode(WatchPlan(5, "lower_core", "LB", false, emptyMap(), 9, listOf(squat), 1, 2)))
        assertEquals(1, plan.getInt("v"))
        assertEquals(5L, plan.getLong("day"))
        assertEquals("lower_core", plan.getString("plan"))
        assertNotNull(plan.getJSONObject("hints"))
        val s = JSONObject(WearCodec.encode(WatchSession("p", 1, 2, null, null, null, listOf(WatchSet("plank", 1, 0, 0.0, 30, 1)), "t")))
        val set = s.getJSONArray("sets").getJSONObject(0)
        assertEquals("plank", set.getString("ex"))
        assertEquals(1, set.getInt("i"))
        assertEquals(2L, s.getLong("end"))
    }
}

package com.akash.agni.sync

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WearCodecTest {

    private val plan = WatchPlan(
        day = 20_800, planValue = "activity:Badminton", unit = "LB", doneToday = true,
        hints = mapOf(
            "goblet_squat" to ExerciseHint(11.3398, "Last time: 25 lb × 12/12/12"),
            "db_bench" to ExerciseHint(0.0, null),
        ),
        sentAt = 1_800_000_000_000,
    )

    private val session = WatchSession(
        planValue = "lower_core", startedAt = 1_800_000_000_000, endedAt = 1_800_002_400_000,
        avgHr = 121, maxHr = 164, kcalTotal = 312.5,
        sets = listOf(WatchSet("goblet_squat", 1, 12, 11.3398, 0), WatchSet("plank", 2, 0, 0.0, 30)),
    )

    private fun withExtraFields(json: String) = JSONObject(json)
        .put("addedLater", "x")
        .put("alsoAddedLater", JSONObject().put("a", 1))
        .toString()

    @Test
    fun planRoundTrip() = assertEquals(plan, WearCodec.decodePlan(WearCodec.encode(plan)))

    @Test
    fun sessionRoundTrip() = assertEquals(session, WearCodec.decodeSession(WearCodec.encode(session)))

    @Test
    fun missingSensorValuesStayNull() {
        val bare = session.copy(avgHr = null, maxHr = null, kcalTotal = null, sets = emptyList())
        assertEquals(bare, WearCodec.decodeSession(WearCodec.encode(bare)))
    }

    @Test
    fun aCalorieReadingThatIsNotANumberIsDropped() {
        assertNull(WearCodec.decodeSession(WearCodec.encode(session.copy(kcalTotal = Double.NaN)))!!.kcalTotal)
    }

    @Test
    fun fieldsFromANewerAppAreIgnored() {
        assertEquals(plan, WearCodec.decodePlan(withExtraFields(WearCodec.encode(plan))))
        assertEquals(session, WearCodec.decodeSession(withExtraFields(WearCodec.encode(session))))
    }

    @Test
    fun brokenJsonGivesNull() {
        listOf("", "not json", "{", "[]", "{}").forEach {
            assertNull(it, WearCodec.decodePlan(it))
            assertNull(it, WearCodec.decodeSession(it))
        }
    }

    @Test
    fun aBrokenSetRejectsTheWholeSession() {
        val json = """{"plan":"lower_core","start":1,"end":2,"sets":[{"reps":10}]}"""
        assertNull(WearCodec.decodeSession(json))
    }
}

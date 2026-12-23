package com.akash.agni

import android.app.Application
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import com.akash.agni.domain.Prefill
import com.akash.agni.domain.prefillFor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PrefillTest {

    @get:Rule
    val t = TestDb()

    /** A machine lift: the dumbbell-only rules of plan item 2.10 don't apply to it. */
    private val pulldown = Block("lat_pulldown", sets = 3, repsMin = 10, repsMax = 12)

    private fun did(exerciseId: String, daysAgo: Int, weightKg: Double, vararg reps: Int) =
        reps.forEachIndexed { i, r -> t.add(setLog(exerciseId, t.daysAgo(daysAgo), r, weightKg, setIndex = i + 1)) }

    private fun prefill(b: Block = pulldown, unit: WeightUnit = WeightUnit.KG): Prefill =
        runBlocking { prefillFor(t.db, unit, b) }

    @Test
    fun theFirstTimeThereIsNoWeight() {
        val p = prefill()
        assertEquals(0.0, p.weightKg, 0.0)
        assertTrue(p.hint!!.startsWith("First time"))
    }

    @Test
    fun belowTheTopOfTheRangeTheWeightStays() {
        did("lat_pulldown", 3, 40.0, 12, 12, 11)
        val p = prefill()
        assertEquals(40.0, p.weightKg, 1e-9)
        // The sets come back newest first; their order isn't the point here.
        assertTrue(p.hint!!.startsWith("Last time: 40 kg × "))
        assertEquals(listOf("11", "12", "12"), p.hint!!.substringAfter("× ").split("/").sorted())
    }

    @Test
    fun theTopOfTheRangeOnEverySetAddsOneStep() {
        did("lat_pulldown", 3, 40.0, 12, 12, 12)
        assertEquals(42.5, prefill().weightKg, 1e-9)
    }

    @Test
    fun theStepIsFivePoundsInPounds() {
        did("lat_pulldown", 3, WeightUnit.LB.toKg(80.0), 12, 12, 12)
        val p = prefill(unit = WeightUnit.LB)
        assertEquals(85.0, WeightUnit.LB.fromKg(p.weightKg), 1e-6)
        assertTrue(p.hint!!.contains("85 lb"))
    }

    @Test
    fun fewerSetsThanPlannedDoNotAddWeight() {
        did("lat_pulldown", 3, 40.0, 12, 12)
        assertEquals(40.0, prefill().weightKg, 1e-9)
    }

    @Test
    fun onlyTheLatestDayCounts() {
        did("lat_pulldown", 7, 50.0, 12, 12, 12)
        did("lat_pulldown", 3, 35.0, 10, 10, 10)
        did("db_bench", 1, 20.0, 12, 12, 12)
        assertEquals(35.0, prefill().weightKg, 1e-9)
    }

    @Test
    fun timedWorkHasNoWeightOrHint() {
        val p = prefill(Block("plank", Kind.TIMED, sets = 3, seconds = 30))
        assertEquals(0.0, p.weightKg, 0.0)
        assertNull(p.hint)
    }

    @Ignore("Plan item 2.1")
    @Test
    fun bodyweightMovesStayAtZero() {
        did("dead_bug", 3, 0.0, 8, 8)
        assertEquals(0.0, prefill(Block("dead_bug", sets = 2, repsMin = 8, perSide = true)).weightKg, 0.0)
    }

    @Ignore("Plan item 2.10")
    @Test
    fun aLightDumbbellGoesToTwentyRepsBeforeItGoesUp() {
        val twenty = WeightUnit.LB.toKg(20.0)
        did("goblet_squat", 3, twenty, 15, 15, 15)
        val p = prefill(Block("goblet_squat", sets = 3, repsMin = 10, repsMax = 15), WeightUnit.LB)
        assertEquals(twenty, p.weightKg, 1e-9)
    }
}

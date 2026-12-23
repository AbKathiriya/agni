package com.akash.agni

import com.akash.agni.domain.WeightTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightTrendTest {

    private val today = 1000L
    private fun at(vararg agoKg: Pair<Int, Double>) = agoKg.map { (today - it.first) to it.second }
    private fun trend(vararg agoKg: Pair<Int, Double>) = WeightTrend.of(at(*agoKg), today)

    @Test
    fun averagesOfTheTwoHalvesGiveTheWeeklyPace() {
        val t = trend(0 to 78.8, 7 to 79.2, 14 to 79.8, 21 to 80.2)!!
        assertEquals(0.5, t.lossPerWeekKg, 1e-9)
        assertEquals(0.625, t.lossPerWeekPct, 1e-9)
        assertTrue(t.steady)
    }

    @Test
    fun oneHeavyDayDoesNotMakeATrend() {
        val t = trend(1 to 80.0, 8 to 80.0, 15 to 80.0, 22 to 80.0, 23 to 80.0, 24 to 80.6)!!
        assertTrue(t.plateau)
    }

    @Test
    fun belowPointTwoPercentAWeekIsAPlateau() {
        assertTrue(trend(0 to 79.75, 7 to 79.75, 14 to 80.0, 21 to 80.0)!!.plateau) // 0.16 %
        assertFalse(trend(0 to 79.6, 7 to 79.6, 14 to 80.0, 21 to 80.0)!!.plateau) // 0.25 %
    }

    @Test
    fun gainingIsNeitherAPlateauNorAWin() {
        val t = trend(0 to 81.0, 7 to 81.0, 14 to 80.0, 21 to 80.0)!!
        assertFalse(t.plateau)
        assertFalse(t.steady)
        assertFalse(t.tooFast)
    }

    @Test
    fun moreThanOnePercentAWeekIsTooFast() =
        assertTrue(trend(0 to 77.0, 7 to 77.0, 14 to 80.0, 21 to 80.0)!!.tooFast)

    @Test
    fun eachHalfNeedsTwoWeighInDays() {
        assertNull(trend(0 to 80.0, 14 to 80.0, 21 to 80.0))
        assertNull(trend(0 to 80.0, 7 to 80.0, 21 to 80.0))
        assertNull(trend(0 to 80.0, 0 to 80.0, 14 to 80.0, 21 to 80.0))
    }

    @Test
    fun theWeighInsMustSpanAboutThreeWeeks() {
        assertNull(trend(10 to 80.0, 13 to 80.0, 14 to 80.0, 17 to 80.0))
        assertNotNull(trend(2 to 80.0, 8 to 80.0, 15 to 80.0, 21 to 80.0))
    }

    @Test
    fun olderThanFourWeeksIsLeftOut() = assertNull(trend(0 to 80.0, 7 to 80.0, 14 to 80.0, 28 to 80.0))
}

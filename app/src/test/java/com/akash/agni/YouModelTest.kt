package com.akash.agni

import com.akash.agni.data.DayKind
import com.akash.agni.domain.LiftSet
import com.akash.agni.ui.you.DayInfo
import com.akash.agni.ui.you.Period
import com.akash.agni.ui.you.TileState
import com.akash.agni.ui.you.measure
import com.akash.agni.ui.you.monthGrid
import com.akash.agni.ui.you.monthTitle
import com.akash.agni.ui.you.strengthProgress
import com.akash.agni.ui.you.tile
import com.akash.agni.ui.you.weightSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class YouModelTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val start = LocalDate.of(2026, 11, 20)
    private val legs = DayInfo(DayKind.LEGS)

    @Test fun theGridRunsInWeeksFromMonday() {
        // 1 December 2026 is a Tuesday and the month has 31 days.
        val grid = monthGrid(YearMonth.of(2026, 12), today, start) { legs }
        assertEquals(35, grid.size)
        assertNull(grid[0])
        assertEquals(LocalDate.of(2026, 12, 1), grid[1]!!.date)
        assertEquals(LocalDate.of(2026, 12, 31), grid[31]!!.date)
        assertEquals(listOf(null, null, null), grid.drop(32))
    }

    @Test fun aMonthThatStartsOnSundayNeedsSixWeeks() {
        // 1 November 2026 is a Sunday.
        val grid = monthGrid(YearMonth.of(2026, 11), today, start) { legs }
        assertEquals(42, grid.size)
        assertEquals(1, grid[6]!!.date.dayOfMonth)
        assertEquals(30, grid.filterNotNull().size)
    }

    @Test fun februaryThatFitsFourWeeksHasNoEmptyCells() {
        // February 2027 starts on a Monday and has 28 days.
        val grid = monthGrid(YearMonth.of(2027, 2), today, start) { legs }
        assertEquals(28, grid.filterNotNull().size)
        assertEquals(28, grid.size)
    }

    @Test fun tileStates() {
        fun state(date: LocalDate, info: DayInfo) = tile(date, today, start, info).state
        val past = today.minusDays(2)
        assertEquals(TileState.UPCOMING, state(today.plusDays(1), legs))
        assertEquals(TileState.TODAY, state(today, legs))
        assertEquals(TileState.DONE, state(today, legs.copy(trained = DayKind.LEGS)))
        assertEquals(TileState.OPEN, state(past, legs))
        assertEquals(TileState.DONE, state(past, DayInfo(DayKind.REST)))
        assertEquals(TileState.DONE, state(past, DayInfo(DayKind.WALK, stepsMet = true)))
        assertEquals(TileState.OPEN, state(past, DayInfo(DayKind.LEGS, stepsMet = true)))
        assertEquals(TileState.BEFORE, state(start.minusDays(1), legs))
    }

    @Test fun aDoneTileTakesTheColorOfWhatWasDone() {
        val t = tile(today.minusDays(1), today, start, DayInfo(DayKind.LEGS, trained = DayKind.WALK))
        assertEquals(DayKind.WALK, t.kind)
        assertEquals("Tuesday 22 December, walk done", t.spoken)
    }

    @Test fun titles() {
        val dec = YearMonth.of(2026, 12)
        assertEquals("Your\nDecember", monthTitle(0, dec, today))
        assertEquals("1 workout\nin December", monthTitle(1, dec, today))
        assertEquals("12 workouts\nin December", monthTitle(12, dec, today))
        assertEquals("3 workouts\nin December 2025", monthTitle(3, YearMonth.of(2025, 12), today))
    }

    @Test fun theWeightLineAveragesFourteenDaysAlsoFromBeforeThePeriod() {
        val weighIns = listOf(100L to 80.0, 113L to 78.0, 114L to 76.0, 130L to 75.0)
        val all = weightSeries(weighIns, 130, Period.ALL)
        assertEquals(listOf(80.0, 79.0, 77.0, 75.0), all.map { it.average })
        val recent = weightSeries(weighIns, 141, Period.W4)
        assertEquals(listOf(114L, 130L), recent.map { it.day })
        assertEquals(77.0, recent.first().average, 0.001)
    }

    @Test fun severalWeighInsOnOneDayCountOnce() {
        assertEquals(79.0, weightSeries(listOf(5L to 80.0, 5L to 78.0), 5, Period.ALL).single().kg, 0.001)
    }

    @Test fun measuresSayTheChangeSinceTheFirstCheckInInNeutralWords() {
        val day = LocalDate.of(2026, 10, 3).toEpochDay()
        val kg = { v: Double -> "%.1f kg".format(v) }
        assertNull(measure("Weight", emptyList(), kg))
        assertEquals("Weight, first check-in 3 Oct", measure("Weight", listOf(day to 80.0), kg)!!.detail)
        assertEquals("Weight, 2.4 kg down since 3 Oct", measure("Weight", listOf(day to 80.0, day + 30 to 77.6), kg)!!.detail)
        assertEquals("Weight, 1.0 kg up since 3 Oct", measure("Weight", listOf(day to 80.0, day + 30 to 81.0), kg)!!.detail)
        assertEquals("Weight, no change since 3 Oct", measure("Weight", listOf(day to 80.0, day + 30 to 80.01), kg)!!.detail)
    }

    @Test fun strengthNeedsTwoDaysAndComparesTheBestSets() {
        val sets = listOf(
            LiftSet("goblet_squat", 1, 0, 10, 40.0),
            LiftSet("goblet_squat", 1, 1, 10, 7.5),
            LiftSet("goblet_squat", 1, 2, 12, 7.5),
            LiftSet("goblet_squat", 9, 1, 8, 12.5),
            LiftSet("leg_press", 9, 1, 8, 60.0),
        )
        val lifts = strengthProgress(sets, listOf("leg_press", "goblet_squat"), { it }, { "$it kg" })
        assertEquals(listOf("goblet_squat"), lifts.map { it.name })
        assertEquals("7.5 kg × 12 to 12.5 kg × 8", lifts.single().text)
        assert(lifts.single().now > lifts.single().then)
        assert(lifts.single().now <= 1f)
    }
}

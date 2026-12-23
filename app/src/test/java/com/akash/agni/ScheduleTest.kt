package com.akash.agni

import android.app.Application
import com.akash.agni.data.Plan
import com.akash.agni.domain.Schedule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ScheduleTest {

    @get:Rule
    val t = TestDb()

    private val schedule get() = Schedule(t.settings)

    /** Next week, so the usual plan is known: Monday legs, Tuesday walk, Sunday rest. */
    private val monday: LocalDate get() = t.today.plusDays(8L - t.today.dayOfWeek.value)
    private val tuesday get() = monday.plusDays(1)
    private val sunday get() = monday.plusDays(6)

    private fun changes() = runBlocking { t.settings.settings.first().planOverrides }
    private fun planOn(d: LocalDate) = Plan.forDate(d, changes())?.id

    @Test
    fun settingADayChangesOnlyThatDay() = runBlocking {
        schedule.set(monday, Plan.activity.copy(title = "Badminton"))
        assertEquals("Badminton", Plan.forDate(monday, changes())?.title)
        assertEquals(1, changes().size)
    }

    @Test
    fun settingADayBackToTheUsualPlanStoresNothing() = runBlocking {
        schedule.set(monday, null)
        assertNull(planOn(monday))
        schedule.set(monday, Plan.lowerCore)
        assertEquals(emptyMap<Long, String>(), changes())
    }

    @Test
    fun swapExchangesTwoDaysAndSwapsBack() = runBlocking {
        schedule.swap(monday, sunday)
        assertNull(planOn(monday))
        assertEquals("lower_core", planOn(sunday))
        schedule.swap(monday, sunday)
        assertEquals(emptyMap<Long, String>(), changes())
    }

    @Test
    fun replaceAndMovePushesTheWorkoutToAnotherDay() = runBlocking {
        schedule.replaceAndMove(monday, Plan.activity.copy(title = "Cricket"), sunday)
        assertEquals("activity", planOn(monday))
        assertEquals("lower_core", planOn(sunday))
        assertEquals("incline_walk", planOn(tuesday))
    }

    @Test
    fun resetRestoresOnlyThatDay() = runBlocking {
        schedule.swap(monday, tuesday)
        schedule.reset(monday)
        assertEquals("lower_core", planOn(monday))
        assertEquals("lower_core", planOn(tuesday))
    }

    @Ignore("Plan item 2.4")
    @Test
    fun oldPlanChangesAreKept() = runBlocking {
        val old = t.today.minusDays(90)
        schedule.set(old, Plan.activity.copy(title = "Hike"))
        assertEquals("activity:Hike", changes()[old.toEpochDay()])
    }
}

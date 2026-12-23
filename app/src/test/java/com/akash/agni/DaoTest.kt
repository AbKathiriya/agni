package com.akash.agni

import android.app.Application
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DaoTest {

    @get:Rule
    val t = TestDb()

    private val dao get() = t.db.workouts()

    @Test
    fun aHiddenSessionLeavesEveryListButKeepsItsMarker() = runBlocking {
        val day = t.daysAgo(1)
        val kept = t.add(session(day))
        val gone = t.add(session(day, source = "Samsung Health", externalId = "hc-1"))
        dao.hide(gone)

        assertEquals(listOf(kept), dao.sessionsOnce(day, day).map { it.id })
        assertEquals(listOf(kept), dao.sessions(day, day).first().map { it.id })
        assertEquals(listOf(kept), dao.recent().first().map { it.id })
        assertEquals(1, dao.completedCount().first())
        assertEquals(1, dao.completedOn(day))
        // Still found by its record id, so it is never imported again.
        val marker = dao.byExternalId("hc-1")!!
        assertEquals(true, marker.hidden)
        assertEquals(false, marker.completed)
    }

    @Test
    fun overlapFindsAnAgniWorkoutInTheSameTime() = runBlocking {
        val day = t.daysAgo(1)
        t.add(session(day, startedAt = millisAt(day, 10), endedAt = millisAt(day, 11)))

        assertNotNull(dao.agniOverlapping(millisAt(day, 10, 5), millisAt(day, 10, 55)))
        assertNotNull(dao.agniOverlapping(millisAt(day, 9, 55), millisAt(day, 11, 5)))
        assertNull(dao.agniOverlapping(millisAt(day, 12), millisAt(day, 13)))
        // Back to back is not the same workout.
        assertNull(dao.agniOverlapping(millisAt(day, 11), millisAt(day, 12)))
        assertNull(dao.agniOverlapping(millisAt(day, 9), millisAt(day, 10)))
    }

    @Test
    fun overlapIgnoresImportedSessions() = runBlocking {
        val day = t.daysAgo(1)
        t.add(session(day, source = "Samsung Health", externalId = "hc-1"))
        assertNull(dao.agniOverlapping(millisAt(day, 10), millisAt(day, 11)))
    }
}

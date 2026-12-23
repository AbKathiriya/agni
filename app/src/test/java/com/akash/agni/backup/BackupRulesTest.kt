package com.akash.agni.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupRulesTest {
    private fun names(count: Int) = (1..count).map { BackupRules.fileName(LocalDate.of(2026, 1, it)) }

    @Test
    fun keepsTheNewestEight() {
        val all = names(11)
        assertEquals(all.take(3).toSet(), BackupRules.toDelete(all.shuffled(), written = all.last()))
        assertTrue(BackupRules.toDelete(names(8), written = names(8).last()).isEmpty())
    }

    @Test
    fun otherFilesAreNeverDeleted() {
        val others = listOf(
            "agni-2020-01-01 (1).json", "agni-2020-01-01.json.part", "my-agni-2020-01-01.json",
            "agni-2020-01-01.JSON", "agni-notes.json", "photo.jpg",
        )
        assertTrue(BackupRules.toDelete(others + names(8), written = names(8).last()).isEmpty())
    }

    @Test
    fun theFileJustWrittenStays() {
        // The phone's date was set back: today's file sorts oldest.
        val written = "agni-2000-01-01.json"
        assertFalse(written in BackupRules.toDelete(names(9) + written, written))
    }

    @Test
    fun oneNotificationAfterThreeFailedWeeks() {
        var state = AutoBackupState(on = true)
        fun fail(day: Long) { state = BackupRules.failed(state, day, "x") }
        fail(100); fail(100); fail(101)
        assertEquals(1, state.failedWeeks)
        fail(107)
        assertFalse(BackupRules.shouldNotify(state))
        fail(114)
        assertTrue(BackupRules.shouldNotify(state))
        state = state.copy(notified = true)
        fail(121)
        assertFalse(BackupRules.shouldNotify(state))
        state = BackupRules.succeeded(state, 128)
        assertEquals(0, state.failedWeeks)
        assertNull(state.error)
        assertEquals(128L, state.lastDay)
    }
}

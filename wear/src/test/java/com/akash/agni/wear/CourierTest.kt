package com.akash.agni.wear

import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WearCodec
import com.akash.agni.wear.sync.Courier
import com.akash.agni.wear.sync.Outbox
import com.akash.agni.wear.sync.SessionLink
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Nothing leaves the watch's outbox until the phone has it. */
class CourierTest {

    @get:Rule
    val dir = TemporaryFolder()

    /** The Data Layer: items the watch put and confirmations the phone put. */
    private class Link : SessionLink {
        val items = mutableSetOf<Long>()
        val saved = mutableSetOf<Long>()
        val puts = mutableListOf<Long>()
        var works = true
        var readable = true
        override suspend fun confirmed() = if (readable) saved.toSet() else emptySet()
        override suspend fun waiting() = if (readable) items.toSet() else null
        override suspend fun put(startedAt: Long, json: String): Boolean {
            if (!works) return false
            items += startedAt
            puts += startedAt
            return true
        }
        override suspend fun deleteConfirmation(startedAt: Long) {
            saved -= startedAt
        }
    }

    private val link = Link()
    private var now = 1_000_000L

    private fun outbox() = Outbox(File(dir.root, "outbox"))

    private fun add(id: Long) = outbox().add(id, WearCodec.encode(WatchSession("lower_core", id, id + 1, null, null, null, emptyList())))

    private fun flush(later: Long = Courier.RESEND_AFTER_MS) = runBlocking {
        now += later
        Courier.flush(outbox(), link, now)
    }

    private fun kept() = outbox().entries().map { it.startedAt }

    @Test
    fun aSessionStaysUntilThePhoneConfirms() {
        add(5)
        flush()
        assertEquals(listOf(5L), kept())
        link.saved += 5
        link.items -= 5
        flush()
        assertEquals(emptyList<Long>(), kept())
        assertEquals(emptySet<Long>(), link.saved)
    }

    @Test
    fun aLostConfirmationIsSentAgainWhileTheItemIsThere() {
        add(5)
        flush()
        flush()
        assertEquals(listOf(5L, 5L), link.puts)
        assertEquals(listOf(5L), kept())
    }

    @Test
    fun twoTriggersAtOnceSendOnce() {
        add(5)
        flush()
        flush(later = 1_000)
        assertEquals(listOf(5L), link.puts)
    }

    @Test
    fun anOldPhoneThatOnlyDeletesTheItemEndsTheResends() {
        add(5)
        flush()
        link.items -= 5
        flush()
        flush()
        assertEquals(listOf(5L), link.puts)
        assertEquals(emptyList<Long>(), kept())
    }

    @Test
    fun aDataLayerThatCannotBeReadDeliversNothing() {
        add(5)
        flush()
        link.items.clear()
        link.readable = false
        flush()
        assertEquals(listOf(5L), kept())
    }

    @Test
    fun daysWithoutThePhoneKeepEverySession() {
        link.works = false
        add(5)
        add(9)
        flush()
        flush(later = 3 * 86_400_000L)
        assertEquals(listOf(5L, 9L), kept())
        link.works = true
        flush()
        assertEquals(setOf(5L, 9L), link.items)
        assertEquals(listOf(5L, 9L), kept())
    }

    @Test
    fun killedAfterThePutButBeforeTheMarkSendsAgain() {
        add(5)
        link.items += 5
        flush()
        assertEquals(listOf(5L), link.puts)
        assertEquals(listOf(5L), kept())
    }

    @Test
    fun aBrokenFileIsSetAsideAndTheOthersStillGo() {
        add(9)
        File(dir.root, "outbox/5.json").writeText("{\"plan\":\"lower_")
        flush()
        assertEquals(listOf(9L), link.puts)
        assertTrue(File(dir.root, "outbox/5.bad").isFile)
    }
}

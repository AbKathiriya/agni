package com.akash.agni.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "workout/session.json") }
    private val store by lazy { SessionStore(file) }
    private val session get() = SessionEngine.completeSet(begin(squat, curl), T0 + 5)

    @Test fun savesAndLoadsAndClears() {
        assertNull(store.load())
        assertNull(store.loadRaw())
        assertTrue(store.save(begin(squat)))
        assertTrue(store.save(session))
        assertEquals(session, SessionStore(file).load())
        assertEquals(listOf("session.json"), file.parentFile!!.list()!!.toList())
        store.clear()
        assertNull(store.load())
        assertNull(store.loadRaw())
    }

    @Test fun aKillWhileWritingLeavesTheOldState() {
        store.save(session)
        File(file.path + ".tmp").writeText("{\"v\":1,\"pla")
        assertEquals(session, store.load())
    }

    @Test fun aFileThatCannotResumeIsSetAsideForSalvage() {
        store.save(session)
        file.writeText(file.readText().replace("leg_curl", "gone_move"))
        assertNull(store.load())
        assertTrue(File(file.path + ".bad").isFile)
        assertEquals(1, SessionCodec.salvageSets(store.loadRaw()!!)!!.second.size)
        store.clear()
        assertNull(store.loadRaw())
    }

    @Test fun clearingANewSessionKeepsAnUnreadBrokenOne() {
        file.parentFile!!.mkdirs()
        file.writeText("broken")
        assertNull(store.load())
        store.save(session)
        assertNotNull(store.load())
        store.clear()
        assertEquals("broken", store.loadRaw())
    }

    @Test fun aFailedSaveReportsFalse() {
        val blocker = folder.newFile("blocker")
        assertEquals(false, SessionStore(File(blocker, "session.json")).save(session))
    }
}

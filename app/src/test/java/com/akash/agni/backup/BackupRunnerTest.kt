package com.akash.agni.backup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate

/** A folder in memory that behaves like a document provider: a taken name gets " (1)". */
class FakeFolder(private val canRename: Boolean = true) : BackupFolder {
    val content = LinkedHashMap<String, ByteArray>()
    var gone: Exception? = null
    var full = false

    private fun entry(name: String) = BackupFolder.Entry(name, name, canRename)
    private fun free(name: String) = if (name in content) "$name (1)" else name

    override fun files(): List<BackupFolder.Entry> {
        gone?.let { throw FolderGone(it) }
        return content.keys.map(::entry)
    }

    override fun create(name: String, mime: String) = free(name).let { content[it] = ByteArray(0); entry(it) }

    override fun write(entry: BackupFolder.Entry): OutputStream = object : ByteArrayOutputStream() {
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (full) throw IOException("write failed: ENOSPC (No space left on device)")
            super.write(b, off, len)
        }

        override fun close() { content[entry.id] = toByteArray() }
    }

    override fun read(entry: BackupFolder.Entry) = content.getValue(entry.id).inputStream()

    override fun rename(entry: BackupFolder.Entry, name: String): BackupFolder.Entry {
        val to = free(name)
        content[to] = content.remove(entry.id)!!
        return entry(to)
    }

    override fun delete(entry: BackupFolder.Entry) { content.remove(entry.id) }

    fun text(name: String) = content[name]?.decodeToString()
}

class BackupRunnerTest {
    private val date = LocalDate.of(2026, 12, 23)
    private val name = "agni-2026-12-23.json"

    private fun older(count: Int) = (1..count).map { "agni-2026-11-%02d.json".format(it) }

    private fun FakeFolder.put(vararg names: String) = names.forEach { content[it] = "kept".toByteArray() }

    private fun run(folder: FakeFolder, text: String = "data", good: Boolean = true) = runBlocking {
        writeBackup(folder, date, write = { it.write(text.toByteArray()); text }, verify = { input, written ->
            good && input.readBytes().decodeToString() == written
        })
    }

    @Test
    fun writesThroughATemporaryNameAndKeepsEight() {
        for (canRename in listOf(true, false)) {
            val folder = FakeFolder(canRename)
            folder.put(*older(9).toTypedArray(), "notes.txt")
            run(folder)
            assertEquals((older(9).drop(2) + name + "notes.txt").toSet(), folder.content.keys)
            assertEquals("data", folder.text(name))
        }
    }

    @Test
    fun aSecondBackupTheSameDayReplacesTheFirst() {
        for (canRename in listOf(true, false)) {
            val folder = FakeFolder(canRename)
            run(folder, "first")
            run(folder, "second")
            assertEquals(setOf(name), folder.content.keys)
            assertEquals("second", folder.text(name))
        }
    }

    @Test
    fun aFileThatDoesNotReadBackDeletesNothing() {
        val folder = FakeFolder()
        folder.put(*older(9).toTypedArray())
        assertThrows(Unreadable::class.java) { run(folder, good = false) }
        assertEquals(older(9).toSet(), folder.content.keys)
    }

    @Test
    fun aFailedSecondBackupKeepsTheFirst() {
        val folder = FakeFolder()
        run(folder, "first")
        assertThrows(Unreadable::class.java) { run(folder, "second", good = false) }
        assertEquals("first", folder.text(name))
    }

    @Test
    fun aFileOfTodayWithMoreInItIsNeverOverwritten() {
        for (canRename in listOf(true, false)) {
            val folder = FakeFolder(canRename)
            fun backUp(text: String) = runBlocking {
                writeBackup(
                    folder, date,
                    write = { it.write(text.toByteArray()); text },
                    verify = { input, written -> input.readBytes().decodeToString() == written },
                    holdsMore = { it.readBytes().size > text.length },
                )
            }
            backUp("everything he had")
            backUp("new phone")
            val second = BackupRules.fileName(date, 2)
            assertEquals("everything he had", folder.text(name))
            assertEquals("new phone", folder.text(second))

            // The next one of the day replaces the small second file, not the first.
            backUp("new phone, more")
            assertEquals(setOf(name, second), folder.content.keys)
            assertEquals("new phone, more", folder.text(second))
        }
    }

    @Test
    fun folderErrorsHavePlainReasons() {
        val folder = FakeFolder().apply { gone = SecurityException("revoked") }
        val gone = assertThrows(FolderGone::class.java) { run(folder) }
        assertEquals("the folder is not there", failureReason(gone))
        assertEquals("the folder is not there", failureReason(SecurityException()))

        val full = FakeFolder().apply { full = true; put(*older(9).toTypedArray()) }
        val error = assertThrows(IOException::class.java) { run(full) }
        assertEquals("there is no space left", failureReason(error))
        assertEquals(older(9).toSet(), full.content.keys)
        assertEquals("the file could not be written", failureReason(IOException("x")))
        assertEquals("The last backup failed: the folder is not there", BackupRules.failureText(failureReason(gone)))
    }
}

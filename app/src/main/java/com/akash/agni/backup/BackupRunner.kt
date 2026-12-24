package com.akash.agni.backup

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/** The folder he picked. [files] throws [FolderGone] when it can't be listed. */
interface BackupFolder {
    data class Entry(val id: String, val name: String, val canRename: Boolean)

    fun files(): List<Entry>
    fun create(name: String, mime: String): Entry
    fun write(entry: Entry): OutputStream
    fun read(entry: Entry): InputStream

    /** The renamed file, or null if the provider would not rename it. */
    fun rename(entry: Entry, name: String): Entry?
    fun delete(entry: Entry)
}

class FolderGone(cause: Throwable? = null) : IOException("Folder not available", cause)

class Unreadable : IOException("The written file did not read back")

/** Why a backup failed, in words for the "Your data" card. */
fun failureReason(e: Throwable): String = when {
    e is FolderGone || e is SecurityException -> "the folder is not there"
    generateSequence(e) { it.cause }.any { "ENOSPC" in it.message.orEmpty() } -> "there is no space left"
    e is Unreadable -> "the saved file did not read back correctly"
    else -> "the file could not be written"
}

/**
 * Writes one backup into [folder], reads it back with [verify], and only then removes old ones.
 * The data goes to a temporary name first where the provider can rename, so that a half-written
 * file never carries a backup's name.
 */
suspend fun <T> writeBackup(
    folder: BackupFolder,
    date: LocalDate,
    write: suspend (OutputStream) -> T,
    verify: suspend (InputStream, T) -> Boolean,
    holdsMore: suspend (InputStream) -> Boolean = { false },
) {
    val before = folder.files()
    // A file of today with more in it stays (say, after a reinstall and before the restore).
    var copy = 1
    while (before.filter { it.name == BackupRules.fileName(date, copy) }
            .any { entry -> folder.read(entry).use { holdsMore(it) } }
    ) copy++
    val name = BackupRules.fileName(date, copy)
    val tempName = BackupRules.tempName(date, copy)
    before.filter { it.name == tempName }.forEach { folder.delete(it) }
    val sameDay = before.filter { it.name == name }

    suspend fun fill(entry: BackupFolder.Entry) {
        val written = folder.write(entry).use { write(it) }
        if (!folder.read(entry).use { verify(it, written) }) throw Unreadable()
    }

    /** Runs [fill] and removes [entry] if that fails, so no broken file stays behind. */
    suspend fun fillNew(entry: BackupFolder.Entry) {
        try {
            fill(entry)
        } catch (e: Throwable) {
            runCatching { folder.delete(entry) }
            throw e
        }
    }

    /** For providers without rename: write under the final name. */
    suspend fun direct() {
        val existing = sameDay.firstOrNull()
        if (existing != null) fill(existing) else fillNew(folder.create(name, "application/json"))
    }

    // Not "application/json": a provider would then add ".json" after ".part".
    val temp = folder.create(tempName, "application/octet-stream")
    if (temp.canRename && temp.name == tempName) {
        fillNew(temp)
        // Today's earlier file must go first, or the provider renames to "name (1)".
        sameDay.forEach { folder.delete(it) }
        if (folder.rename(temp, name) == null) {
            fillNew(folder.create(name, "application/json"))
            runCatching { folder.delete(temp) }
        }
    } else {
        folder.delete(temp)
        direct()
    }

    // The backup is safe now; failing to tidy up is not a failed backup.
    runCatching {
        val files = folder.files()
        val old = BackupRules.toDelete(files.map { it.name } + name, written = name)
        files.filter { it.name in old }.forEach { runCatching { folder.delete(it) } }
    }
}

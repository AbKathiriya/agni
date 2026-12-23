package com.akash.agni.wear.sync

import com.akash.agni.sync.WearCodec
import java.io.File
import java.io.FileOutputStream

/** Writes [text] so that a kill in the middle leaves the old file, never half of the new one. */
internal fun File.writeAtomically(text: String): Boolean = runCatching {
    absoluteFile.parentFile?.mkdirs()
    val tmp = File(path + ".tmp")
    FileOutputStream(tmp).use {
        it.write(text.toByteArray(Charsets.UTF_8))
        it.flush()
        it.fd.sync()
    }
    tmp.renameTo(this)
}.getOrDefault(false)

/**
 * Finished workouts that the phone has not confirmed yet: `<startedAt>.json`, plus `<startedAt>.sent` once it
 * was handed to the Data Layer. A file leaves only through [remove], so a workout survives any number of
 * kills, restarts and days without the phone.
 */
class Outbox(private val dir: File) {

    /** [sentAt] is when the session was last put as a data item; null if it never was. */
    data class Entry(val startedAt: Long, val json: String, val sentAt: Long?)

    private fun file(id: Long) = File(dir, "$id.json")
    private fun marker(id: Long) = File(dir, "$id.sent")

    /** False if the disk refused. Adding the same workout again replaces it. */
    fun add(startedAt: Long, json: String): Boolean = file(startedAt).writeAtomically(json)

    fun contains(startedAt: Long) = file(startedAt).isFile

    /** A file that cannot be read as a session is set aside (never deleted), so it can't block the others. */
    fun entries(): List<Entry> = dir.listFiles().orEmpty()
        .filter { it.name.endsWith(".json") }
        .mapNotNull { f ->
            val id = f.name.removeSuffix(".json").toLongOrNull() ?: return@mapNotNull null
            val json = runCatching { f.readText(Charsets.UTF_8) }.getOrNull() ?: return@mapNotNull null
            if (WearCodec.decodeSession(json) == null) {
                f.renameTo(File(dir, "$id.bad"))
                return@mapNotNull null
            }
            Entry(id, json, marker(id).takeIf { it.isFile }?.let { m -> m.readText().trim().toLongOrNull() ?: 0L })
        }
        .sortedBy { it.startedAt }

    fun markSent(startedAt: Long, at: Long) {
        marker(startedAt).writeAtomically(at.toString())
    }

    fun remove(startedAt: Long) {
        // The marker goes first: a kill in between only sends the session once more.
        marker(startedAt).delete()
        file(startedAt).delete()
    }
}

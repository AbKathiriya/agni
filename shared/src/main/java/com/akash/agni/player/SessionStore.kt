package com.akash.agni.player

import java.io.File
import java.io.FileOutputStream

/**
 * The one file that lets a workout survive a process kill. Each save writes a temporary file next to it,
 * syncs it to disk and renames it over the old one, so a kill in the middle leaves the old state, never half
 * a file. Blocking: callers choose the dispatcher. Use one instance per file.
 *
 * On start: [load]; if it gives null, pass [loadRaw] (when not null) to [SessionCodec.salvageSets], save
 * what comes out, then [clear].
 */
class SessionStore(private val file: File) {
    private val tmp = File(file.path + ".tmp")
    private val bad = File(file.path + ".bad")

    /** False if the disk refused; the last good state is then still there. */
    @Synchronized
    fun save(s: Session): Boolean = runCatching {
        file.absoluteFile.parentFile?.mkdirs()
        FileOutputStream(tmp).use {
            it.write(SessionCodec.encode(s).toByteArray(Charsets.UTF_8))
            it.flush()
            it.fd.sync()
        }
        tmp.renameTo(file)
    }.getOrDefault(false)

    /** Null if there is no session, or if it cannot be resumed; that file is then kept as `<name>.bad`. */
    @Synchronized
    fun load(): Session? {
        val text = read(file) ?: return null
        val session = SessionCodec.decode(text)
        if (session == null) file.renameTo(bad)
        return session
    }

    /** The stored text; if there is no current file, that of the last one that could not be resumed. */
    @Synchronized
    fun loadRaw(): String? = read(file) ?: read(bad)

    /** Removes what [loadRaw] returns. A set-aside file that was never looked at stays for later. */
    @Synchronized
    fun clear() {
        tmp.delete()
        if (!file.delete()) bad.delete()
    }

    private fun read(f: File): String? = runCatching { if (f.isFile) f.readText(Charsets.UTF_8) else null }.getOrNull()
}

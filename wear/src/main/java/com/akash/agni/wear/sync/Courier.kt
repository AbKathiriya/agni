package com.akash.agni.wear.sync

/** The part of the Data Layer that delivery needs. Sessions are named by their start time. */
interface SessionLink {
    /** Sessions the phone confirmed; empty if that can't be read. */
    suspend fun confirmed(): Set<Long>

    /** Session data items that still exist; null if that can't be read. */
    suspend fun waiting(): Set<Long>?

    /** True once the Data Layer stored the item (it syncs when the phone is connected). */
    suspend fun put(startedAt: Long, json: String): Boolean

    suspend fun deleteConfirmation(startedAt: Long)
}

/**
 * Moves the outbox to the phone. A workout leaves the outbox only when
 * - the phone confirmed that it saved it, or
 * - we handed it over before and the data item is gone: only the phone deletes it, and an old phone app
 *   deletes it without a confirmation (so this also prevents endless resends).
 * Everything else is put again; the phone saves a session once, however often it arrives.
 */
object Courier {
    /** An item that is still there is not put again sooner than this, so two quick triggers can't ping-pong. */
    const val RESEND_AFTER_MS = 60_000L

    suspend fun flush(outbox: Outbox, link: SessionLink, now: Long) {
        val confirmed = link.confirmed()
        val entries = outbox.entries()
        val waiting = if (entries.isEmpty()) null else link.waiting()
        for (e in entries) {
            val id = e.startedAt
            val delivered = id in confirmed || (e.sentAt != null && waiting != null && id !in waiting)
            if (delivered) {
                outbox.remove(id)
                continue
            }
            val recently = e.sentAt != null && now - e.sentAt in 0 until RESEND_AFTER_MS
            if (!recently && link.put(id, e.json)) outbox.markSent(id, now)
        }
        confirmed.filterNot(outbox::contains).forEach { link.deleteConfirmation(it) }
    }
}

package com.akash.agni.wear.workout

import com.akash.agni.data.WeightUnit
import com.akash.agni.player.DoneSet
import com.akash.agni.player.Header
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionCodec
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.SessionStore
import com.akash.agni.player.toWatchSet
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WearCodec
import com.akash.agni.wear.sync.Outbox
import com.akash.agni.wear.sync.writeAtomically
import java.io.File

/** The files of the running workout: `session.json` and `session-meta.json`. */
class SessionVault(dir: File) {
    val store = SessionStore(File(dir, "session.json"))
    private val metaFile = File(dir, "session-meta.json")

    fun saveMeta(meta: Meta) {
        metaFile.writeAtomically(meta.encode())
    }

    /** Null if there is none for the workout that started at [startedAt]. */
    fun loadMeta(startedAt: Long): Meta? =
        runCatching { Meta.decode(metaFile.readText()) }.getOrNull()?.takeIf { it.startedAt == startedAt }

    fun clear() {
        store.clear()
        metaFile.delete()
    }
}

/**
 * The running workout and what of it is on disk: the session after every change, the heart-rate totals at
 * most every [META_EVERY_MS] and with each set. So a kill at any moment loses at most some heart samples.
 */
class LiveWorkout(private val vault: SessionVault, session: Session, meta: Meta, now: Long) {
    var session: Session = session
        private set
    var meta: Meta = meta
        private set
    private var metaSavedAt = now

    init {
        vault.store.save(session)
        vault.saveMeta(meta)
    }

    fun apply(new: Session, now: Long) {
        if (new == session) return
        val setsChanged = new.sets != session.sets
        session = new
        vault.store.save(new)
        if (setsChanged) saveMeta(now)
    }

    fun heartRate(bpm: Int, now: Long) = sample(meta.totals.heartRate(bpm), now)

    fun calories(total: Double, now: Long) = sample(meta.totals.calories(total), now)

    fun update(now: Long, change: (Meta) -> Meta) {
        meta = change(meta)
        saveMeta(now)
    }

    private fun sample(totals: Totals, now: Long) {
        meta = meta.copy(totals = totals)
        if (now - metaSavedAt >= META_EVERY_MS || now < metaSavedAt) saveMeta(now)
    }

    private fun saveMeta(now: Long) {
        vault.saveMeta(meta)
        metaSavedAt = now
    }

    companion object {
        const val META_EVERY_MS = 15_000L
    }
}

fun watchSession(s: Session, meta: Meta?): WatchSession = WatchSession(
    planValue = s.planValue,
    startedAt = s.startedAt,
    endedAt = s.endedAt ?: s.sets.maxOfOrNull { it.at } ?: s.startedAt,
    avgHr = meta?.totals?.avgHr,
    maxHr = meta?.totals?.maxHr,
    kcalTotal = meta?.totals?.kcal,
    sets = s.sets.map(DoneSet::toWatchSet),
    title = s.title,
    blocks = s.blocks,
)

/**
 * Puts a finished session in the outbox and only then forgets it. False (and nothing is deleted) if the
 * disk refused. A kill in between is repaired by [recover], which does the same again.
 */
fun handOver(s: Session, meta: Meta?, vault: SessionVault, outbox: Outbox): Boolean {
    val session = watchSession(s, meta)
    if (!outbox.add(session.startedAt, WearCodec.encode(session))) return false
    vault.clear()
    return true
}

sealed interface Recovery {
    /** Nothing to ask him: there was no workout, or it was finished and is now in the outbox. */
    data object None : Recovery

    /** A workout was cut off; offer "Resume", "Save" and "Discard". */
    data class Interrupted(val session: Session, val meta: Meta) : Recovery
}

/** What to do with the stored files when no workout is running. */
fun recover(vault: SessionVault, outbox: Outbox, unit: WeightUnit): Recovery {
    val session = vault.store.load()
    if (session == null) {
        val (header, sets) = vault.store.loadRaw()?.let(SessionCodec::salvageSets) ?: return Recovery.None
        if (sets.isEmpty() || outbox.add(header.startedAt, WearCodec.encode(salvaged(header, sets, vault)))) vault.clear()
        return Recovery.None
    }
    val meta = vault.loadMeta(session.startedAt)
    if (session.phase == Phase.DONE) {
        handOver(session, meta, vault, outbox)
        return Recovery.None
    }
    return Recovery.Interrupted(session, meta ?: Meta(session.startedAt, unit, emptyMap()))
}

/** A session that this build can't continue (say, after an older version was installed) still has its sets. */
private fun salvaged(header: Header, sets: List<DoneSet>, vault: SessionVault): WatchSession {
    val meta = vault.loadMeta(header.startedAt)
    return WatchSession(
        planValue = header.planValue,
        startedAt = header.startedAt,
        endedAt = header.endedAt ?: sets.maxOf { it.at }.coerceAtLeast(header.startedAt),
        avgHr = meta?.totals?.avgHr,
        maxHr = meta?.totals?.maxHr,
        kcalTotal = meta?.totals?.kcal,
        sets = sets.map(DoneSet::toWatchSet),
        title = header.title,
    )
}

/** "Save" on the resume screen. */
fun saveInterrupted(r: Recovery.Interrupted, vault: SessionVault, outbox: Outbox, now: Long): Boolean =
    handOver(SessionEngine.finish(r.session, now), r.meta, vault, outbox)

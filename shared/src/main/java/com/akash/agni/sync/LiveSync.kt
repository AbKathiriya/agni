package com.akash.agni.sync

import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionCodec
import org.json.JSONObject
import java.io.File

enum class Device { PHONE, WATCH }

/** The workout as one device has it. [discarded]: it was thrown away there, so nothing of it may be saved. */
data class LiveState(val from: Device, val session: Session, val discarded: Boolean = false)

/**
 * Keeps one workout the same on the phone and the watch.
 *
 * Both run the same [Session] with the same engine. Timers store their end time, so after one exchange both
 * count down together without any more messages. Only a change is sent, always as the whole state:
 *
 * - Every button raises [Session.rev]. The higher one wins, on both devices.
 * - A timer that ends by itself raises [Session.auto]. Both devices do that at the same moment, so usually
 *   nothing is new. If one of them slept through it, the one further on wins, and in a tie the watch, which
 *   stays awake during a timer.
 * - Without a connection each device goes on alone. The Data Layer delivers the last state when they meet again.
 *
 * Two different workouts: the one that was started last goes on, and what was done in the other one is saved.
 */
object LiveSync {
    /** A workout that is older than this is not taken over from a device that never ended it. */
    const val OLD_AFTER_MS = 12 * 60 * 60_000L

    enum class Decision {
        /** Nothing new. */
        KEEP,
        /** Go on from the other device's state (it can be DONE: then save it). Also starts a workout here. */
        TAKE,
        /** Save the workout here first, then [TAKE]. */
        REPLACE,
        /** It was thrown away on the other device. */
        DROP,
    }

    /**
     * What to do with [remote]. [local] is the workout here, null for none. [ended] says whether a workout
     * (by its start time) was already ended here; the other device may not know that yet.
     */
    fun decide(local: Session?, remote: LiveState, now: Long, ended: (Long) -> Boolean = { false }): Decision {
        val r = remote.session
        if (local != null && local.startedAt == r.startedAt) {
            if (local.phase == Phase.DONE) return Decision.KEEP
            val order = compareValuesBy(r, local, Session::rev, Session::auto)
            val tieIsTheirs = remote.from == Device.WATCH && !same(r, local)
            if (order < 0 || (order == 0 && !tieIsTheirs)) return Decision.KEEP
            return if (remote.discarded) Decision.DROP else Decision.TAKE
        }
        if (remote.discarded || r.phase == Phase.DONE || ended(r.startedAt) || now - r.startedAt > OLD_AFTER_MS) return Decision.KEEP
        if (local == null || local.phase == Phase.DONE) return Decision.TAKE
        return if (r.startedAt > local.startedAt) Decision.REPLACE else Decision.KEEP
    }

    /** [new] with its counters raised, if it differs from [old] in more than the cues already given. */
    fun stamp(old: Session?, new: Session, auto: Boolean): Session = when {
        old == null || old.startedAt != new.startedAt -> new.copy(rev = 1, auto = 0)
        same(old, new) -> new
        auto -> new.copy(rev = old.rev, auto = old.auto + 1)
        else -> new.copy(rev = old.rev + 1, auto = 0)
    }

    /** The other device's [remote] state for use here: cues of the same timer that were given here stay given. */
    fun adopt(local: Session?, remote: Session): Session {
        val sameTimer = local != null && local.startedAt == remote.startedAt && local.phaseEndsAt != null &&
            local.phaseEndsAt == remote.phaseEndsAt && local.phaseTotalSec == remote.phaseTotalSec
        return if (sameTimer) remote.copy(cueMark = maxOf(local!!.cueMark, remote.cueMark)) else remote
    }

    /** Whether both show the same thing. */
    fun same(a: Session, b: Session) =
        a.copy(cueMark = 0, rev = 0, auto = 0) == b.copy(cueMark = 0, rev = 0, auto = 0)

    fun encode(s: LiveState): String = JSONObject()
        .put("v", 1).put("from", s.from.name).put("discarded", s.discarded)
        .put("session", JSONObject(SessionCodec.encode(s.session)))
        .toString()

    /** Null if it is broken, or from a newer build with an exercise that this one does not have. */
    fun decode(json: String): LiveState? = runCatching {
        val o = JSONObject(json)
        val session = SessionCodec.decode(o.getJSONObject("session").toString()) ?: return null
        LiveState(Device.valueOf(o.getString("from")), session, o.optBoolean("discarded"))
    }.getOrNull()
}

/** The start times of the last workouts that ended here, so that an old state of one can't start it again. */
class EndedWorkouts(private val file: File) {
    @Synchronized
    fun add(startedAt: Long) {
        val ids = (read() - startedAt + startedAt).takeLast(20)
        runCatching { file.writeText(ids.joinToString("\n")) }
    }

    @Synchronized
    operator fun contains(startedAt: Long) = startedAt in read()

    private fun read(): List<Long> =
        runCatching { file.readLines().mapNotNull { it.toLongOrNull() } }.getOrDefault(emptyList())
}

/** The heart rate that the watch measured. */
data class Pulse(val bpm: Int) {
    fun encode(): ByteArray = bpm.toString().toByteArray()

    companion object {
        fun decode(bytes: ByteArray): Pulse? =
            String(bytes).toIntOrNull()?.takeIf { it in 30..230 }?.let(::Pulse)
    }
}

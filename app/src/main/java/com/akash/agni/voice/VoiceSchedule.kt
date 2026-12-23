package com.akash.agni.voice

/** What the coach voice needs to know about the screen right now. */
data class VoiceMoment(
    /** Changes for each new set: block, set number and exercise. */
    val setKey: String,
    val exerciseId: String,
    val name: String,
    /** 0 is the warm-up set. */
    val set: Int,
    val sets: Int,
    val resting: Boolean,
    val paused: Boolean,
    /** Seconds on the running timer; 0 in a rep set. */
    val secondsLeft: Int,
    /** Length of the timer; 0 in a rep set. */
    val totalSeconds: Int,
    /** Seconds of one side of a two-sided hold; 0 for everything else. */
    val sideSeconds: Int = 0,
    /** Hard or easy part of an interval block; null outside one. */
    val hard: Boolean? = null,
    /** The guide's short cues for this exercise. */
    val cues: List<String> = emptyList(),
)

/**
 * Decides what the coach says, and when. It is fed about four times a second while the player is on screen,
 * and says little: the name of the set, one cue in a set, and the moments where a timer asks you to act.
 * In the background nothing is fed in, so only the alert of WorkoutAlerts sounds there.
 */
class VoiceSchedule {
    private var last: VoiceMoment? = null
    private var lastAt = 0L
    /** Time this set has run without pauses. */
    private var ranMs = 0L
    private var cueSaid = false
    private var switched = false
    private var tenSaid = false
    private val nextCue = HashMap<String, Int>()

    /** The phrases that are due at [now], in the order to say them. */
    fun next(m: VoiceMoment, now: Long): List<String> {
        val before = last
        // A long gap means that the screen was away: what happened then is old news.
        val away = before != null && now - lastAt > STALE_MS
        val newSet = before == null || before.setKey != m.setKey || before.resting != m.resting
        if (newSet) {
            ranMs = 0
            cueSaid = false
            switched = false
            tenSaid = false
        } else if (!away && !m.paused && before?.paused == false) {
            ranMs += now - lastAt
        }
        last = m
        lastAt = now
        if (m.paused) return emptyList()
        val out = mutableListOf<String>()
        if (m.resting) {
            if (!tenSaid && m.totalSeconds >= MIN_REST_FOR_TEN && m.secondsLeft in 1..10) {
                tenSaid = true
                if (m.secondsLeft >= 8) out += "10 seconds left"
            }
            return out
        }
        if (newSet) {
            val afterRest = before?.resting == true && !away
            out += (if (afterRest) "Go. " else "") + title(m)
        }
        if (m.hard != null && (newSet || before?.hard != m.hard)) out += if (m.hard) "Hard" else "Easy"
        if (!switched && m.sideSeconds > 0 && m.secondsLeft in 1..m.sideSeconds) {
            switched = true
            if (m.secondsLeft > m.sideSeconds - 3) out += "Switch sides"
        }
        val due = if (m.totalSeconds > 0) m.totalSeconds * 500L else CUE_AFTER_MS
        // Interval blocks already speak at every change; a cue on top would be noise.
        if (!cueSaid && !newSet && m.hard == null && m.cues.isNotEmpty() && ranMs >= due) {
            cueSaid = true
            val i = nextCue.getOrDefault(m.exerciseId, 0)
            nextCue[m.exerciseId] = i + 1
            out += m.cues[i % m.cues.size]
        }
        return out
    }

    private fun title(m: VoiceMoment) = when {
        m.set == 0 -> "${m.name}, warm-up set"
        m.sets <= 1 -> m.name
        else -> "${m.name}, set ${m.set} of ${m.sets}"
    }

    private companion object {
        const val CUE_AFTER_MS = 6_000L
        const val STALE_MS = 3_000L
        const val MIN_REST_FOR_TEN = 20
    }
}

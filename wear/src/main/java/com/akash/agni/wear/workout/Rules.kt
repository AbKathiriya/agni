package com.akash.agni.wear.workout

import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.player.Cue
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.sync.WatchPlan
import kotlinx.coroutines.withTimeoutOrNull

/* The watch's decisions, without Android, so that they can be tested. */

/** Who records an exercise in Health Services right now. Only one app can at a time. */
enum class Owner { NONE, OURS, OTHER }

enum class Recording { START, ATTACH, SKIP }

/**
 * [resumed]: the workout was running before (app or watch restart), so our own exercise is taken up again
 * instead of starting a second one. [takeOver]: he said to use Agni although another app is recording.
 */
fun recordingAction(owner: Owner, resumed: Boolean, takeOver: Boolean): Recording = when {
    owner == Owner.OTHER && !takeOver -> Recording.SKIP
    owner == Owner.OURS && resumed -> Recording.ATTACH
    else -> Recording.START
}

/** How long to wait for Health Services to say who records. It can stay silent (seen on an emulator). */
const val OWNER_WAIT_MS = 4_000L

/** The answer of [ask], or null if none came within [ms]. */
suspend fun ownerWithin(ms: Long = OWNER_WAIT_MS, ask: suspend () -> Owner): Owner? = withTimeoutOrNull(ms) { ask() }

enum class Ask { GRANTED, REQUEST, SETTINGS }

/** Android stops showing the dialog after a permanent denial: then only the app settings can help. */
fun askFor(granted: Boolean, askedBefore: Boolean, showsRationale: Boolean): Ask = when {
    granted -> Ask.GRANTED
    askedBefore && !showsRationale -> Ask.SETTINGS
    else -> Ask.REQUEST
}

/**
 * The permission that guards the heart sensor. An app that targets Android 16 asks for the heart rate alone on
 * a watch with API 36 or newer; older watches only know the old sensor permission.
 */
fun heartPermission(sdk: Int): String =
    if (sdk >= 36) "android.permission.health.READ_HEART_RATE" else "android.permission.BODY_SENSORS"

/** A "health" foreground service is only legal with at least one of the two (targetSdk 34 and up). */
fun mayRunAsHealthService(heart: Boolean, activity: Boolean) = heart || activity

/** Vibration for a cue, or null for none (the half-rest cue is for the phone's voice). */
fun buzzMs(cue: Cue): Long? = when (cue) {
    Cue.COUNTDOWN -> 40L
    Cue.SWITCH_SIDES, Cue.HARD, Cue.EASY -> 150L
    Cue.WORK_END, Cue.REST_END -> 400L
    Cue.HALF_REST -> null
}

private const val WAKE_MARGIN_MS = 10_000L

/**
 * How long to hold the wake lock from [now]: only while a timer runs (rest, timed set, cardio). Rep sets,
 * pauses and the summary let the watch sleep. The margin releases it even if we somehow miss the end.
 */
fun wakeMs(s: Session, now: Long): Long? {
    if (s.phase == Phase.DONE) return null
    val end = s.phaseEndsAt ?: return null
    return (end - now).coerceIn(0L, s.phaseTotalSec * 1000L) + WAKE_MARGIN_MS
}

/** The workout to run for [planValue]: today's exact blocks from the phone when it sent them for this plan. */
fun workoutFor(planValue: String, today: WatchPlan?): Workout? {
    val workout = Plan.fromValue(planValue) ?: return null
    val blocks = today?.takeIf { it.planValue == planValue }?.blocks
    return if (blocks.isNullOrEmpty()) workout else workout.copy(blocks = blocks)
}

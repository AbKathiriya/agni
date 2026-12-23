package com.akash.agni.form

/** What to change before or during a check, so that the camera can see you. */
enum class Hint(val text: String) {
    NOBODY("Step into the picture"),
    STEP_BACK("Step back"),
    HIDDEN("Show your whole side"),
    TURN("Turn side-on"),
    OK("I can see you"),
}

/** The hint that holds for most of [recent], the frames of about the last second. */
fun framingHint(move: Move, recent: List<BodyFrame>): Hint {
    if (recent.isEmpty()) return Hint.NOBODY
    val left = nearSideIsLeft(recent, move)
    val views = recent.map { view(it, move, left) }
    if (views.count { it == View.FINE } * 2 > recent.size) {
        return if (median(recent.mapNotNull(::shoulderTurn)) > MAX_TURN) Hint.TURN else Hint.OK
    }
    return when (views.filter { it != View.FINE }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key) {
        View.CUT_OFF -> Hint.STEP_BACK
        View.HIDDEN -> Hint.HIDDEN
        else -> Hint.NOBODY
    }
}

enum class Stage { FRAMING, COUNTDOWN, RECORDING, DONE }

/** What the live screen shows at one moment. */
data class Live(
    val stage: Stage = Stage.FRAMING,
    val hint: Hint = Hint.NOBODY,
    val countdown: Int = 0,
    /** Reps, or seconds for a hold. */
    val count: Int = 0,
    val title: String = "",
    val line: String = "",
    /** Set when [stage] is [Stage.DONE]. */
    val result: Analysis? = null,
)

/**
 * One check from the first camera frame to the result: it waits until you are in the picture, counts down,
 * records, and stops by itself [QUIET_MS] after your last rep, so that you do not have to walk to the phone.
 * Not thread safe; the camera calls it from one thread.
 */
class CheckSession(val move: Move) {
    private val recent = ArrayDeque<BodyFrame>()
    private val frames = ArrayList<BodyFrame>()
    private var okSince: Long? = null
    private var countdownFrom: Long? = null
    private var analysedAt = 0L
    private var startNow = false

    var live = Live(title = "Get in place.", line = SETUP_LINE)
        private set

    fun on(frame: BodyFrame): Live {
        if (live.stage == Stage.DONE) return live
        val now = frame.timeMs
        recent.addLast(frame)
        while (now - recent.first().timeMs > 1000) recent.removeFirst()
        val hint = framingHint(move, recent.toList())
        when (live.stage) {
            Stage.FRAMING -> {
                okSince = if (hint == Hint.OK) okSince ?: now else null
                if (startNow || okSince?.let { now - it >= STEADY_MS } == true) {
                    countdownFrom = now
                    live = live.copy(stage = Stage.COUNTDOWN, hint = hint, countdown = COUNTDOWN_S, title = "Get ready.", line = "")
                } else {
                    live = live.copy(hint = hint)
                }
            }
            Stage.COUNTDOWN -> {
                val left = COUNTDOWN_S - ((now - countdownFrom!!) / 1000).toInt()
                live = if (left > 0) {
                    live.copy(hint = hint, countdown = left)
                } else {
                    live.copy(
                        stage = Stage.RECORDING, hint = hint, countdown = 0,
                        title = if (move.hold) "Hold." else "Go.",
                        line = if (move.hold) "I stop 4 seconds after you come down." else "I stop 4 seconds after your last rep.",
                    )
                }
            }
            Stage.RECORDING -> {
                frames.add(frame)
                live = live.copy(hint = hint)
                if (now - analysedAt >= ANALYSE_MS) read(now)
                if (now - frames.first().timeMs >= MAX_MS) stop()
            }
            Stage.DONE -> Unit
        }
        return live
    }

    private fun read(now: Long) {
        analysedAt = now
        val a = FormAnalyzer.analyze(move, frames)
        // While the pictures do not allow a judgement, the count on screen stays as it was.
        if (a.cantTell == null) {
            val last = a.reps.lastOrNull()
            val fault = last?.failed?.firstOrNull()
            live = live.copy(
                count = a.count,
                title = when {
                    move.hold -> "Holding."
                    fault != null -> fault.fixTitle
                    else -> "Rep ${a.count}."
                },
                line = when {
                    fault != null -> "Next rep: " + fault.cue.replaceFirstChar { it.lowercase() }
                    else -> live.line
                },
            )
            val ended = a.lastEndMs
            if (ended != null && !a.moving && now - ended >= QUIET_MS) stop()
        }
    }

    /** Skips the wait for a good picture and starts the countdown with the next frame. */
    fun startCountdown() {
        startNow = true
    }

    /** Ends the check and judges everything recorded. */
    fun stop(): Live {
        if (live.stage != Stage.DONE) {
            live = live.copy(stage = Stage.DONE, result = FormAnalyzer.analyze(move, frames))
        }
        return live
    }

    companion object {
        const val COUNTDOWN_S = 5
        const val QUIET_MS = 4000L
        private const val STEADY_MS = 1500L
        private const val ANALYSE_MS = 400L
        private const val MAX_MS = 180_000L
        const val SETUP_LINE = "The countdown starts when I can see all of you from the side."
    }
}

package com.akash.agni.ui.form

import androidx.lifecycle.ViewModel
import com.akash.agni.form.Analysis
import com.akash.agni.form.BodyFrame
import com.akash.agni.form.CheckLog
import com.akash.agni.form.CheckRecord
import com.akash.agni.form.CheckSession
import com.akash.agni.form.Live
import com.akash.agni.form.Move
import com.akash.agni.form.Stage
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FormScreenName { SETUP, DENIED, LIVE, RESULT }

/** What the check screens show. */
data class FormUi(
    val move: Move,
    val screen: FormScreenName = FormScreenName.SETUP,
    val live: Live = Live(title = "Get in place.", line = CheckSession.SETUP_LINE),
    /** The camera that looks at the same side as the screen, so that you can see yourself. */
    val front: Boolean = true,
    /** The latest frame and how far the screen's picture is turned from it, for the outline. */
    val frame: BodyFrame? = null,
    val turn: Int = 0,
    val cameraFailed: Boolean = false,
    /**
     * The test questions after a result. Both start blank, so that the app's own count is never stored as
     * yours, and nothing is stored before "Save".
     */
    val real: Int? = null,
    val right: Boolean? = null,
    val saved: Boolean = false,
    /** Why the camera closed again, for the setup page. */
    val notice: String? = null,
) {
    val result: Analysis? get() = live.result
}

class FormViewModel(private val move: Move, private val log: CheckLog) : ViewModel() {
    private val state = MutableStateFlow(FormUi(move))
    val ui = state.asStateFlow()
    private var session = CheckSession(move)

    fun show(screen: FormScreenName) = synchronized(this) {
        state.value = state.value.copy(screen = screen, cameraFailed = false)
    }

    /** A new check, from the camera view. */
    fun start() = synchronized(this) {
        session = CheckSession(move)
        state.value = FormUi(move, FormScreenName.LIVE, session.live, state.value.front)
    }

    fun switchCamera() = synchronized(this) {
        session = CheckSession(move)
        state.value = state.value.copy(front = !state.value.front, live = session.live, frame = null)
    }

    /** Called from the camera thread. */
    fun onFrame(frame: BodyFrame, turn: Int) = synchronized(this) {
        if (state.value.screen != FormScreenName.LIVE) return@synchronized
        // The phone was turned: points from before and after do not fit together. Reps already recorded are
        // judged; before that the check starts again.
        val before = state.value.frame
        if (before != null && before.width != frame.width) {
            if (state.value.live.stage == Stage.RECORDING) {
                publish(session.stop(), before, state.value.turn)
                return@synchronized
            }
            session = CheckSession(move)
        }
        val live = session.on(frame)
        // A frame arrived, so the camera works (again).
        state.value = state.value.copy(cameraFailed = false)
        publish(live, frame, turn)
    }

    /** With no frames yet nothing can count down, so say so; the countdown starts if they come. */
    fun startCountdown() = synchronized(this) {
        session.startCountdown()
        noFrames()
    }

    /** The camera opened but has sent nothing. */
    fun noFrames() = synchronized(this) {
        if (state.value.screen == FormScreenName.LIVE && state.value.frame == null) cameraFailed()
    }

    /** Nobody got into place: close the camera, so that it does not run on with the screen lit. */
    fun framingTimedOut() = synchronized(this) {
        val s = state.value
        if (s.screen != FormScreenName.LIVE || s.live.stage != Stage.FRAMING) return@synchronized
        session = CheckSession(move)
        state.value = FormUi(move, FormScreenName.SETUP, session.live, s.front, notice = TIMED_OUT)
    }

    fun finish() = synchronized(this) { publish(session.stop(), state.value.frame, state.value.turn) }

    fun cameraFailed() = synchronized(this) { state.value = state.value.copy(cameraFailed = true) }

    private fun publish(live: Live, frame: BodyFrame?, turn: Int) {
        val done = live.stage == Stage.DONE
        state.value = state.value.copy(
            live = live, frame = frame, turn = turn,
            screen = if (done) FormScreenName.RESULT else FormScreenName.LIVE,
        )
    }

    fun setReal(n: Int) = synchronized(this) {
        if (!state.value.saved) state.value = state.value.copy(real = n.coerceAtLeast(0))
    }

    fun setRight(right: Boolean) = synchronized(this) {
        if (!state.value.saved) state.value = state.value.copy(right = right)
    }

    /** Stores one test result, once, when you have given both answers. */
    fun save() = synchronized(this) {
        val s = state.value
        val a = s.result
        val real = s.real
        val right = s.right
        if (a == null || a.cantTell != null || real == null || right == null || s.saved) return@synchronized
        log.add(CheckRecord(LocalDate.now().toString(), move, a.count, real, a.fixes.map { it.check.name }, right))
        state.value = s.copy(saved = true)
    }

    private companion object {
        const val TIMED_OUT = "The camera closed: I did not see you in place for 2 minutes. Open it when you are ready."
    }
}

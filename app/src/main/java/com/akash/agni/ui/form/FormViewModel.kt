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
    /** The test questions after a result: your own count, and your answer once given. */
    val real: Int = 0,
    val answered: Boolean? = null,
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
        // The phone was turned: points from before and after do not fit together.
        val before = state.value.frame
        if (before != null && before.width != frame.width) session = CheckSession(move)
        publish(session.on(frame), frame, turn)
    }

    fun startCountdown() = synchronized(this) { session.startCountdown() }

    fun finish() = synchronized(this) { publish(session.stop(), state.value.frame, state.value.turn) }

    fun cameraFailed() = synchronized(this) { state.value = state.value.copy(cameraFailed = true) }

    private fun publish(live: Live, frame: BodyFrame?, turn: Int) {
        val done = live.stage == Stage.DONE
        state.value = state.value.copy(
            live = live, frame = frame, turn = turn,
            screen = if (done) FormScreenName.RESULT else FormScreenName.LIVE,
            real = if (done) live.result?.count ?: 0 else 0,
        )
    }

    fun setReal(n: Int) = synchronized(this) {
        if (state.value.answered == null) state.value = state.value.copy(real = n.coerceAtLeast(0))
    }

    /** Stores one test result; only the first answer counts. */
    fun answer(right: Boolean) = synchronized(this) {
        val s = state.value
        val a = s.result
        if (a == null || a.cantTell != null || s.answered != null) return@synchronized
        log.add(
            CheckRecord(LocalDate.now().toString(), move, a.count, s.real, a.fixes.map { it.check.name }, right),
        )
        state.value = s.copy(answered = right)
    }
}

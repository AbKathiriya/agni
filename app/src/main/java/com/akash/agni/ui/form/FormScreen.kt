package com.akash.agni.ui.form

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.container
import com.akash.agni.form.CheckLog
import com.akash.agni.form.Hint
import com.akash.agni.form.Move
import com.akash.agni.form.Stage
import com.akash.agni.player.Phase
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.guide.guideKind
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.voice.CoachVoice
import java.io.File
import kotlinx.coroutines.delay

private const val FRAMING_LIMIT_MS = 120_000L
private const val FIRST_FRAME_MS = 8_000L

/** The answers of the test phase. */
fun checkLog(context: Context) = CheckLog(File(context.filesDir, "form_checks.jsonl"))

/** The camera check of one exercise. It reads the workout and never changes it. */
@Composable
fun FormScreen(exerciseId: String, nav: AppNav) {
    val move = Move.of(exerciseId)
    if (move == null) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val context = LocalContext.current
    val vm: FormViewModel = viewModel(key = "form_$exerciseId") { FormViewModel(move, checkLog(context.applicationContext)) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val inWorkout = remember { context.container.workout.session.value.let { it != null && it.phase != Phase.DONE } }

    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.start() else vm.show(FormScreenName.DENIED)
    }
    fun open() = if (allowed()) vm.start() else ask.launch(Manifest.permission.CAMERA)
    // Back from the app's settings with the camera now allowed.
    LifecycleResumeEffect(ui.screen) {
        if (ui.screen == FormScreenName.DENIED && allowed()) vm.show(FormScreenName.SETUP)
        onPauseOrDispose { }
    }

    // A window flag, not the view's: the player behind clears the view's when it leaves.
    // Only while the camera is on.
    val live = ui.screen == FormScreenName.LIVE
    DisposableEffect(live) {
        val window = (context as? ComponentActivity)?.window
        if (live) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    val framing = live && ui.live.stage == Stage.FRAMING
    LaunchedEffect(framing) {
        if (framing) {
            delay(FRAMING_LIMIT_MS)
            vm.framingTimedOut()
        }
    }
    val waiting = live && ui.frame == null
    LaunchedEffect(waiting, ui.front) {
        if (waiting) {
            delay(FIRST_FRAME_MS)
            vm.noFrames()
        }
    }

    val prefs = remember { context.getSharedPreferences("coach", Context.MODE_PRIVATE) }
    var voiceOn by remember { mutableStateOf(prefs.getBoolean("voice", true)) }
    val voice = remember { CoachVoice(context) }
    DisposableEffect(Unit) {
        voice.prepare()
        onDispose { voice.shutdown() }
    }
    Speak(ui, voiceOn, voice)

    PosterTheme(guideKind(exerciseId), LocalDark.current || ui.screen == FormScreenName.LIVE) {
        when (ui.screen) {
            FormScreenName.SETUP -> SetupContent(move, nav::back, ui.notice, ::open)
            FormScreenName.DENIED -> DeniedContent(nav::back, { ask.launch(Manifest.permission.CAMERA) }) {
                val here = Uri.fromParts("package", context.packageName, null)
                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, here)) }
            }
            FormScreenName.LIVE -> {
                BackHandler { vm.show(FormScreenName.SETUP) }
                LiveContent(
                    ui, voiceOn,
                    LiveActions(
                        close = nav::back,
                        voice = {
                            voiceOn = !voiceOn
                            if (!voiceOn) voice.stop()
                            prefs.edit().putBoolean("voice", voiceOn).apply()
                        },
                        switch = vm::switchCamera,
                        startNow = vm::startCountdown,
                        finish = vm::finish,
                    ),
                ) { modifier -> FormCamera(ui.front, vm::onFrame, vm::cameraFailed, modifier) }
            }
            FormScreenName.RESULT -> ResultContent(
                ui, if (inWorkout) "Back to the set" else "Back",
                ResultActions(back = nav::back, again = vm::start, setReal = vm::setReal, setRight = vm::setRight, save = vm::save),
            )
        }
    }
}

/** You stand 2.5 m from the screen, so the phone says what to do. */
@Composable
private fun Speak(ui: FormUi, on: Boolean, voice: CoachVoice) {
    val live = ui.live
    val phrase = when {
        ui.screen == FormScreenName.RESULT ->
            if (live.result?.cantTell == null) "Done. ${live.result?.count} ${if (ui.move.hold) "seconds" else "reps"}."
            else live.result?.cantTell?.title
        ui.screen != FormScreenName.LIVE -> null
        live.stage == Stage.COUNTDOWN -> "${live.countdown}"
        live.stage == Stage.RECORDING && !ui.move.hold && live.count > 0 -> "${live.count}"
        live.stage == Stage.RECORDING -> live.title
        live.hint != Hint.OK && ui.frame != null -> live.hint.text
        else -> null
    }
    LaunchedEffect(phrase, on) {
        if (on && phrase != null) voice.say(listOf(phrase))
    }
}

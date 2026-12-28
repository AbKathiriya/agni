package com.akash.agni.ui.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.Kind
import com.akash.agni.player.Phase
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.form.formCheckAction
import com.akash.agni.ui.guide.GuideContent
import com.akash.agni.ui.guide.guideUi
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.workout.PlayerViewModel
import com.akash.agni.ui.workout.VideoDialog
import com.akash.agni.ui.workout.moment
import com.akash.agni.voice.CoachVoice
import com.akash.agni.voice.VoiceSchedule
import com.akash.agni.workout.DiscardDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private enum class Panel { NONE, MENU, SWAP, HURT }

/** The workout screens: how to do it, the set, the rest and the finish. */
@Composable
fun WorkoutPlayer(planValue: String, nav: AppNav) {
    val context = LocalContext.current
    val c = context.container
    val vm: PlayerViewModel = viewModel(key = "player_$planValue") {
        PlayerViewModel(
            c.workout, c.db, createSavedStateHandle(), c.settings.settings.map { it.weightUnit },
            { c.health.latestHeartRate(withinMinutes = 5) }, planValue,
            loadWorkout = { c.brain.workoutFor(it) },
            pain = c.pain,
            overrides = { c.settings.settings.first().planOverrides },
            liveHeartRate = c.wear::liveHeartRate,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val unit by vm.unit.collectAsStateWithLifecycle()
    val guide = c.guide
    val dark = LocalDark.current
    val moment = state.moment(unit)
    val kind = dayKindOf(state.planValue)

    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }
    var area by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmEnd by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var video by rememberSaveable { mutableStateOf<String?>(null) }

    // ---------- voice ----------
    // Off until the stored choice is read, so that nothing is spoken by mistake.
    val voiceOn by c.settings.coachVoice.collectAsStateWithLifecycle(initialValue = false)
    var voiceMissing by remember { mutableStateOf(false) }
    var explainVoice by remember { mutableStateOf(false) }
    val voice = remember { CoachVoice(context) { voiceMissing = true } }
    val schedule = remember { VoiceSchedule() }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    LaunchedEffect(voiceOn) { if (voiceOn) voice.prepare() else voice.stop() }
    fun toggleVoice() {
        if (voiceMissing) {
            explainVoice = true
            return
        }
        val on = !voiceOn
        c.scope.launch { c.settings.setCoachVoice(on) }
    }

    // Keep the screen on while training.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // Timers store their end time; this only redraws, gives cues and speaks, and stops when the screen is hidden.
    val owner = LocalLifecycleOwner.current
    val speaking by rememberUpdatedState(voiceOn && !state.learn && panel == Panel.NONE)
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            c.wear.listenForPulse(true)
            try {
                while (true) {
                    vm.tick()
                    if (speaking) {
                        vm.state.value.moment(vm.unit.value)?.let {
                            voice.say(schedule.next(voiceMoment(it, guide), SystemClock.elapsedRealtime()))
                        }
                    }
                    delay(250)
                }
            } finally {
                c.wear.listenForPulse(false)
            }
        }
    }
    // A timed set waits while you read.
    val reading = state.session != null && (state.learn || panel != Panel.NONE || confirmEnd)
    DisposableEffect(reading) {
        if (reading) vm.hold()
        onDispose { if (reading) vm.release() }
    }
    // Back only works on a resumed screen, so wait for that.
    LaunchedEffect(state.gone) {
        if (state.gone) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { nav.back() }
    }
    if (state.gone) return

    Box(Modifier.fillMaxSize()) {
        when {
            state.unsafe -> PosterTheme(kind, dark) {
                MessageContent(
                    "Not today.",
                    "Every move in ${state.title} loads the area that hurts. Rest, or tell the coach in Settings when it is better.",
                    "Back", nav::back,
                )
            }
            state.otherWorkout != null -> PosterTheme(kind, dark) {
                MessageContent(
                    if (state.saveFailed) "Not saved yet." else "One is open.",
                    "${state.otherWorkout} is " + (if (state.saveFailed) "not saved yet. " else "still going. ") +
                        "Save what you did there, then start ${state.title}.",
                    "Save and start", { vm.saveOtherAndStart() }, "Not now", nav::back,
                )
            }
            state.done -> PosterTheme(kind, dark) {
                val result = state.result
                when {
                    state.nothing -> MessageContent(
                        "Nothing logged.", "That is fine. Start again when you are ready.", "Back to today", nav::back,
                    )
                    result != null -> DoneContent(result, nav::back)
                    state.saveFailed -> MessageContent(
                        "Not saved yet.", "Your sets are safe on this phone.", "Try again", vm::retrySave,
                        "Back to today", nav::back,
                    )
                    else -> MessageContent("Saving.", "One moment.", null, {})
                }
            }
            moment == null || state.history == null -> PosterTheme(kind, dark) {
                MessageContent("Getting ready.", "One moment.", null, {})
            }
            else -> {
                val s = moment.session
                val block = s.shownBlock
                if (state.learn) {
                    // Leaving before the first set leaves no half-started workout behind.
                    val leave = { if (state.learnAuto && s.sets.isEmpty()) vm.discard() else vm.closeLearn() }
                    BackHandler(onBack = leave)
                    PosterTheme(kind, dark) {
                        val note = liveUi(moment, guide).painNote
                        GuideContent(
                            guideUi(block.exerciseId, guide, moment.history, unit, block.swaps.toSet(), note),
                            onBack = leave,
                            onVideo = { video = block.exercise.youtubeUrl },
                            onUse = { vm.swap(it) },
                            onOffer = { if (it in block.swaps) vm.swap(it) else nav.guide(it) },
                            topTrailing = { VoiceButton(voiceOn) { toggleVoice() } },
                            // A timer that this view holds stays paused, so that the check can't log a set.
                            onCheckForm = formCheckAction(block.exerciseId) {
                                if (vm.isHeld) vm.pauseFromMenu()
                                nav.form(block.exerciseId)
                            },
                            action = {
                                PillButton(
                                    when {
                                        !state.learnAuto -> "Back to the set"
                                        block.kind == Kind.CARDIO -> "Start"
                                        else -> "Start sets"
                                    },
                                    vm::closeLearn, Modifier.fillMaxWidth(), icon = PosterIcons.Play,
                                )
                            },
                        )
                    }
                } else if (s.phase == Phase.REST) {
                    PosterTheme(kind, dark = true) {
                        val ui = restUi(moment, guide)
                        RestContent(
                            ui, canSwap = block.swaps.isNotEmpty(), voiceOn = voiceOn,
                            actions = RestActions(
                                close = { confirmEnd = true }, voice = ::toggleVoice, menu = { panel = Panel.MENU },
                                rate = vm::rateLast, lighter = { vm.stepWeight(-1) }, how = vm::openLearn,
                                busy = { panel = Panel.SWAP }, hurt = { area = null; panel = Panel.HURT },
                                addTime = { vm.addRest(15) }, start = vm::skipRest, pause = vm::togglePause,
                            ),
                        )
                        Announce(announcement(true, moment.secondsLeft, s.phaseTotalSec, null, 0))
                    }
                } else {
                    val ui = liveUi(moment, guide)
                    // Interval blocks change the color of the whole field between hard and easy.
                    val field = if (ui.mode != LiveMode.INTERVALS) kind else if (ui.hard) DayKind.UPPER else DayKind.WALK
                    PosterTheme(field, dark) {
                        LiveContent(
                            ui, voiceOn,
                            LiveActions(
                                close = { confirmEnd = true }, voice = ::toggleVoice, menu = { panel = Panel.MENU },
                                how = vm::openLearn, busy = { panel = Panel.SWAP }, hurt = { area = null; panel = Panel.HURT },
                                reps = vm::setReps, weight = vm::stepWeight, done = vm::completeSet, pause = vm::togglePause,
                            ),
                        )
                        Announce(
                            announcement(
                                false, moment.secondsLeft, s.phaseTotalSec, ui.hard.takeIf { ui.mode == LiveMode.INTERVALS },
                                if (ui.mode == LiveMode.HOLD && block.perSide) block.seconds else 0,
                            ),
                        )
                    }
                }
                PosterTheme(kind, dark || (s.phase == Phase.REST && !state.learn)) {
                    when (panel) {
                        Panel.MENU -> MenuSheet(
                            // The sheet itself holds a running timer, so only your own pause counts here.
                            paused = s.isPaused && !vm.isHeld,
                            canUndo = s.sets.isNotEmpty(),
                            canGoBack = s.shownBlockIndex > 0,
                            actions = MenuActions(
                                pause = vm::pauseFromMenu,
                                undo = vm::undoLastSet, previous = vm::previousExercise, skip = vm::skipExercise,
                                // Asks first, as the X does.
                                finish = { confirmEnd = true },
                            ),
                            elapsedSec = state.elapsedSec,
                            onClose = { panel = Panel.NONE },
                        )
                        Panel.SWAP -> SwapSheet(
                            block.swaps,
                            onPick = { panel = Panel.NONE; vm.swap(it) },
                            onClose = { panel = Panel.NONE },
                        )
                        Panel.HURT -> {
                            val avoid = avoided(guide.pain, state.pain)
                            HurtSheet(
                                hurtUi(guide, area) { safeExercise(it, block, avoid) },
                                HurtActions(
                                    choose = { area = it; vm.reportPain(it, block.exerciseId) },
                                    useSafe = { id ->
                                        panel = Panel.NONE
                                        vm.replaceForPain(id, avoid)
                                    },
                                    skip = { panel = Panel.NONE; vm.skipExercise() },
                                    mistake = { area?.let { a -> c.scope.launch { c.pain.undo(a) } }; panel = Panel.NONE },
                                    close = { panel = Panel.NONE },
                                ),
                            )
                        }
                        Panel.NONE -> Unit
                    }
                }
                NotificationAsk()
            }
        }
    }

    if (confirmEnd) {
        val done = state.session?.setsDone ?: 0
        AlertDialog(
            onDismissRequest = { confirmEnd = false },
            title = { Text("End workout?") },
            text = {
                Text(
                    if (done == 0) "Nothing is logged yet."
                    else "Finish early keeps the $done " + (if (done == 1) "set" else "sets") + " you did.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmEnd = false; vm.finish() }) { Text("Finish early") } },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    TextButton(onClick = { confirmEnd = false; confirmDiscard = true }) { Text("Discard") }
                    TextButton(onClick = { confirmEnd = false }) { Text("Keep going") }
                }
            },
        )
    }
    if (confirmDiscard) {
        DiscardDialog(state.session?.setsDone ?: 0, onDiscard = vm::discard, onDismiss = { confirmDiscard = false })
    }
    if (explainVoice) {
        AlertDialog(
            onDismissRequest = { explainVoice = false },
            title = { Text("No voice on this phone") },
            text = { Text("The coach voice needs a text-to-speech engine with English. Add one in your phone's settings, under Text-to-speech.") },
            confirmButton = { TextButton(onClick = { explainVoice = false }) { Text("OK") } },
        )
    }
    video?.let { url -> PosterTheme(kind, dark) { VideoDialog(url, onClose = { video = null }) } }
}

/** Asked once, at your first workout. The player works without the permission. */
@Composable
private fun NotificationAsk() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("workout", Context.MODE_PRIVATE) }
    var ask by remember {
        mutableStateOf(
            !prefs.getBoolean("askedNotifications", false) &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED,
        )
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    if (!ask) return
    fun answered() {
        prefs.edit().putBoolean("askedNotifications", true).apply()
        ask = false
    }
    AlertDialog(
        onDismissRequest = ::answered,
        title = { Text("Rest alerts") },
        text = { Text("Agni can tell you when a rest ends, even with the phone locked.") },
        confirmButton = {
            TextButton(onClick = { answered(); request.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow") }
        },
        dismissButton = { TextButton(onClick = ::answered) { Text("Not now") } },
    )
}

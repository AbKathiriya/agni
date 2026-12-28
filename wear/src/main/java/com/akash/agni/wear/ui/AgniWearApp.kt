package com.akash.agni.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.wear.PhoneSync
import com.akash.agni.wear.widget.WidgetUpdates
import com.akash.agni.wear.workout.ExerciseTracker
import com.akash.agni.wear.workout.Recovery
import com.akash.agni.wear.workout.WorkoutService
import com.akash.agni.wear.workout.recover
import com.akash.agni.wear.workout.workoutFor
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val HOME = "home"
private const val PLAYER = "player"

@Composable
fun AgniWearApp(reopened: Int, dimmed: Dimmed?, startAsked: String? = null, onStartTaken: () -> Unit = {}) {
    val context = LocalContext.current
    val nav = rememberSwipeDismissableNavController()
    val ui by WorkoutService.ui.collectAsStateWithLifecycle()
    // By start time, so that a new workout opens the player even if the last summary was never closed.
    val active = ui?.session?.startedAt

    // Plan from the phone: stored copy first (offline), then ask the phone for a fresh one.
    LaunchedEffect(Unit) {
        PhoneSync.load(context)
        PhoneSync.loadLive(context)
        PhoneSync.requestRefresh(context)
        PhoneSync.flush(context)
    }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        client.addListener(PhoneSync.listener)
        onDispose { client.removeListener(PhoneSync.listener) }
    }

    // A workout that runs on the phone runs here too, as soon as the app is open. A finished one's summary gives way.
    val offered by WorkoutService.offered.collectAsStateWithLifecycle()
    LaunchedEffect(offered?.session?.startedAt) {
        val now = WorkoutService.ui.value
        if (offered != null && (now == null || now.summary != null)) WorkoutService.follow(context)
    }

    // A running workout always opens on the player; a finished one returns home.
    LaunchedEffect(active, reopened) {
        val route = nav.currentBackStackEntry?.destination?.route
        if (active != null && route != PLAYER) nav.navigate(PLAYER)
        if (active == null && route == PLAYER) nav.popBackStack()
    }

    // Start on the widget. A running workout stays (the player opens above); a finished one's summary closes,
    // and the home screen then starts the new one.
    LaunchedEffect(startAsked) {
        val now = WorkoutService.ui.value
        if (startAsked != null && now != null) {
            if (now.summary == null) onStartTaken() else WorkoutService.close(context)
        }
    }

    AgniWearTheme(ui?.session?.let { dayKindOf(it.planValue) } ?: DayKind.LEGS) {
        CompositionLocalProvider(LocalDimmed provides (dimmed != null)) {
            Box(Modifier.fillMaxSize().background(WatchColors.Night)) {
                // No clock of its own on the screens: the design has none, and the dimmed screen draws one.
                AppScaffold(timeText = {}) {
                    SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
                        composable(HOME) {
                            HomeScreen(startAsked, onStartTaken, onOpenPlayer = { nav.navigate(PLAYER) })
                        }
                        composable(PLAYER) {
                            val state = ui
                            if (state != null) PlayerScreen(state, onClose = { WorkoutService.close(context) })
                        }
                    }
                }
                if (dimmed != null) AmbientScreen(dimmed)
            }
        }
    }
}

/** Over everything else while the screen is dimmed, so that the screens below keep their state. */
@Composable
private fun AmbientScreen(dimmed: Dimmed) {
    val ui by WorkoutService.ui.collectAsStateWithLifecycle()
    val time = rememberClockFormat()
    val session = ui?.session
    // Read the clock again at each update and each change of the workout, not for each heart sample.
    val now = remember(dimmed.tick, session) { System.currentTimeMillis() }
    val state = ui
    val face = if (session != null && state != null) {
        ambientFace(
            session, state.unit, now, time,
            discarded = state.summary?.discarded == true, ended = state.summary != null,
        )
    } else {
        val today = PhoneSync.todayWorkout()
        AmbientFace("Agni", today?.dayKind?.label ?: "Rest", emptyList())
    }
    AmbientContent(face, time(now), dimmed)
}

@Composable
private fun HomeScreen(startAsked: String?, onStartTaken: () -> Unit, onOpenPlayer: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plan by PhoneSync.plan.collectAsStateWithLifecycle()
    val ui by WorkoutService.ui.collectAsStateWithLifecycle()
    val running = ui?.takeIf { it.summary == null }

    // The day can change while the app stays in memory.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val today = remember(plan, resumes) {
        PhoneSync.todayWorkout()?.let { planned ->
            todayOf(planned, workoutFor(Plan.valueOf(planned), PhoneSync.todayPlan()) ?: planned)
        }
    }
    val synced = plan?.day == LocalDate.now().toEpochDay()
    val doneToday = synced && plan?.doneToday == true

    // A workout that was cut off (the app or the watch restarted). Finished ones go to the outbox here.
    var interrupted by remember { mutableStateOf<Recovery.Interrupted?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    LaunchedEffect(running == null, resumes) {
        interrupted = if (running != null) null
        else recover(WorkoutService.vault(context), PhoneSync.outbox(context), PhoneSync.unit()) as? Recovery.Interrupted
        PhoneSync.flush(context)
    }

    var request by remember { mutableStateOf<StartRequest?>(null) }
    fun start(w: Workout) {
        request = StartRequest(Plan.valueOf(w))
    }
    // The widget's Start goes the same way as the button here. A workout that was cut off is asked about first.
    LaunchedEffect(startAsked, ui == null) {
        if (startAsked == null || ui != null) return@LaunchedEffect
        // The coach's blocks and weights, also when the app has just started.
        PhoneSync.load(context)
        PhoneSync.loadLive(context)
        if (WorkoutService.offered.value != null) {
            // It runs on the phone already, and the app follows it.
            onStartTaken()
            return@LaunchedEffect
        }
        val cutOff = recover(WorkoutService.vault(context), PhoneSync.outbox(context), PhoneSync.unit())
        if (cutOff !is Recovery.Interrupted && request == null) request = StartRequest(startAsked)
        onStartTaken()
    }

    val asking = request
    val cut = interrupted
    if (asking != null) {
        Preflight(asking, onDone = { request = null; interrupted = null })
    } else if (cut != null && running == null) {
        AskScreen("Your ${cut.session.title} workout was interrupted. ${cut.session.setsDone} sets done.") {
            Choice("Resume", primary = true) { request = StartRequest(null) }
            Choice("Save") {
                if (WorkoutService.endInterrupted(context, cut, discard = false)) {
                    interrupted = null
                    WidgetUpdates.refresh(context)
                    scope.launch {
                        ExerciseTracker.endOurs(context)
                        PhoneSync.flush(context)
                    }
                }
            }
            Choice(if (confirmDiscard) "Tap again to discard" else "Discard", secondary = "Nothing is saved") {
                if (confirmDiscard) {
                    WorkoutService.endInterrupted(context, cut, discard = true)
                    interrupted = null
                    WidgetUpdates.refresh(context)
                    scope.launch { ExerciseTracker.endOurs(context) }
                }
                confirmDiscard = !confirmDiscard
            }
        }
    } else {
        val state = HomeState(
            today = today,
            running = running?.session?.title,
            doneToday = doneToday,
            synced = synced,
            others = Plan.all.filter { it.id != Plan.activity.id && it.id != today?.workout?.id },
        )
        HomeContent(state, onStart = ::start, onResume = onOpenPlayer)
    }
}

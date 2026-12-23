package com.akash.agni.wear.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.wear.PhoneSync
import com.akash.agni.wear.workout.ExerciseTracker
import com.akash.agni.wear.workout.Recovery
import com.akash.agni.wear.workout.WorkoutService
import com.akash.agni.wear.workout.recover
import com.akash.agni.wear.workout.saveInterrupted
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val HOME = "home"
private const val PLAYER = "player"

@Composable
fun AgniWearApp(reopened: Int) {
    val context = LocalContext.current
    val nav = rememberSwipeDismissableNavController()
    val ui by WorkoutService.ui.collectAsStateWithLifecycle()
    // By start time, so that a new workout opens the player even if the last summary was never closed.
    val active = ui?.session?.startedAt

    // Plan from the phone: stored copy first (offline), then ask the phone for a fresh one.
    LaunchedEffect(Unit) {
        PhoneSync.load(context)
        PhoneSync.requestRefresh(context)
        PhoneSync.flush(context)
    }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        client.addListener(PhoneSync.listener)
        onDispose { client.removeListener(PhoneSync.listener) }
    }

    // A running workout always opens on the player; a finished one returns home.
    LaunchedEffect(active, reopened) {
        val route = nav.currentBackStackEntry?.destination?.route
        if (active != null && route != PLAYER) nav.navigate(PLAYER)
        if (active == null && route == PLAYER) nav.popBackStack()
    }

    AgniWearTheme {
        SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
            composable(HOME) { HomeScreen(onOpenPlayer = { nav.navigate(PLAYER) }) }
            composable(PLAYER) {
                val state = ui
                if (state != null) PlayerScreen(state, onClose = { WorkoutService.close(context) })
            }
        }
    }
}

@Composable
private fun HomeScreen(onOpenPlayer: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plan by PhoneSync.plan.collectAsStateWithLifecycle()
    val ui by WorkoutService.ui.collectAsStateWithLifecycle()
    val running = ui?.takeIf { it.summary == null }

    // The day can change while the app stays in memory.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val today = remember(plan, resumes) { PhoneSync.todayWorkout() }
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

    val listState = rememberScalingLazyListState()
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
    ) {
        val asking = request
        val cut = interrupted
        if (asking != null) {
            Preflight(asking, onDone = { request = null; interrupted = null })
        } else if (cut != null && running == null) {
            AskScreen("Your ${cut.session.title} workout was interrupted. ${cut.session.setsDone} sets done.") {
                Choice("Resume", primary = true) { request = StartRequest(null) }
                Choice("Save") {
                    if (saveInterrupted(cut, WorkoutService.vault(context), PhoneSync.outbox(context), System.currentTimeMillis())) {
                        interrupted = null
                        scope.launch {
                            ExerciseTracker.endOurs(context)
                            PhoneSync.flush(context)
                        }
                    }
                }
                Choice(if (confirmDiscard) "Tap again to discard" else "Discard", secondary = "Nothing is saved") {
                    if (confirmDiscard) {
                        WorkoutService.vault(context).clear()
                        interrupted = null
                        scope.launch { ExerciseTracker.endOurs(context) }
                    }
                    confirmDiscard = !confirmDiscard
                }
            }
        } else {
        }
    }
}

@Composable
private fun HomeScreen(onOpenPlayer: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plan by PhoneSync.plan.collectAsStateWithLifecycle()
    val ui by WorkoutService.ui.collectAsStateWithLifecycle()
    val running = ui?.takeIf { it.summary == null }

    // The day can change while the app stays in memory.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val today = remember(plan, resumes) { PhoneSync.todayWorkout() }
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

    val listState = rememberScalingLazyListState()
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
    ) {
        val asking = request
        val cut = interrupted
        if (asking != null) {
            Preflight(asking, onDone = { request = null; interrupted = null })
        } else if (cut != null && running == null) {
            AskScreen("Your ${cut.session.title} workout was interrupted. ${cut.session.setsDone} sets done.") {
                Choice("Resume", primary = true) { request = StartRequest(null) }
                Choice("Save") {
                    if (saveInterrupted(cut, WorkoutService.vault(context), PhoneSync.outbox(context), System.currentTimeMillis())) {
                        interrupted = null
                        scope.launch {
                            ExerciseTracker.endOurs(context)
                            PhoneSync.flush(context)
                        }
                    }
                }
                Choice(if (confirmDiscard) "Tap again to discard" else "Discard", secondary = "Nothing is saved") {
                    if (confirmDiscard) {
                        WorkoutService.vault(context).clear()
                        interrupted = null
                        scope.launch { ExerciseTracker.endOurs(context) }
                    }
                    confirmDiscard = !confirmDiscard
                }
            }
        } else {
        ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
            item {
                ListHeader {
                    Text(
                        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE")),
                        style = MaterialTheme.typography.title3,
                    )
                }
            }
            if (running != null) {
                item {
                    Chip(
                        onClick = onOpenPlayer,
                        label = { Text("Resume", maxLines = 1) },
                        secondaryLabel = { Text(running.session.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        colors = ChipDefaults.gradientBackgroundChipColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (today != null) {
                item {
                    Chip(
                        onClick = { start(today) },
                        label = { Text(today.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        secondaryLabel = {
                            Text(if (doneToday) "Done today ✓ · again?" else "${today.minutes} min · +${today.xp} XP", maxLines = 1)
                        },
                        colors = if (doneToday) ChipDefaults.secondaryChipColors() else ChipDefaults.gradientBackgroundChipColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                item {
                    Text(
                        "Rest day. Recover well.",
                        style = MaterialTheme.typography.body2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
            if (running == null) {
                item { ListHeader { Text("Other workouts", color = MaterialTheme.colors.onSurfaceVariant) } }
                Plan.all.filter { it.id != Plan.activity.id && it.id != today?.id }.forEach { w ->
                    item {
                        Chip(
                            onClick = { start(w) },
                            label = { Text(w.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            secondaryLabel = { Text("${w.minutes} min", maxLines = 1) },
                            colors = ChipDefaults.secondaryChipColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item {
                Text(
                    if (synced) "Synced with your phone" else "Open Agni on your phone to sync your plan",
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
        }
    }
}

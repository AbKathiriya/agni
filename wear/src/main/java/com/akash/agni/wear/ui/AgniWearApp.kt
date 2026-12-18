package com.akash.agni.wear.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.akash.agni.wear.workout.WorkoutService
import com.google.android.gms.wearable.Wearable
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val HOME = "home"
private const val PLAYER = "player"

@Composable
fun AgniWearApp(reopened: Int) {
    val context = LocalContext.current
    val nav = rememberSwipeDismissableNavController()
    val engine by WorkoutService.engine.collectAsStateWithLifecycle()

    // Plan from the phone: stored copy first (offline), then ask the phone for a fresh one.
    LaunchedEffect(Unit) {
        PhoneSync.load(context)
        PhoneSync.requestRefresh(context)
    }
    DisposableEffect(Unit) {
        val client = Wearable.getDataClient(context)
        client.addListener(PhoneSync.listener)
        onDispose { client.removeListener(PhoneSync.listener) }
    }

    // A running workout always opens on the player; a finished one returns home.
    LaunchedEffect(engine, reopened) {
        val route = nav.currentBackStackEntry?.destination?.route
        if (engine != null && route != PLAYER) nav.navigate(PLAYER)
        if (engine == null && route == PLAYER) nav.popBackStack()
    }

    AgniWearTheme {
        SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
            composable(HOME) { HomeScreen(onOpenPlayer = { nav.navigate(PLAYER) }) }
            composable(PLAYER) {
                val e = engine
                if (e != null) PlayerScreen(e, onClose = { WorkoutService.close(context) })
            }
        }
    }
}

@Composable
private fun HomeScreen(onOpenPlayer: () -> Unit) {
    val context = LocalContext.current
    val plan by PhoneSync.plan.collectAsStateWithLifecycle()
    val engine by WorkoutService.engine.collectAsStateWithLifecycle()
    val today = remember(plan) { PhoneSync.todayWorkout() }
    val synced = plan?.day == LocalDate.now().toEpochDay()
    val doneToday = synced && plan?.doneToday == true

    var pending by remember { mutableStateOf<Workout?>(null) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Start either way; without the sensor permission the workout just runs without heart rate.
        pending?.let { WorkoutService.start(context, Plan.valueOf(it)) }
        pending = null
    }
    fun start(w: Workout) {
        if (WorkoutService.canMeasure(context)) {
            WorkoutService.start(context, Plan.valueOf(w))
        } else {
            pending = w
            val wanted = mutableListOf(Manifest.permission.BODY_SENSORS, Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
            permissions.launch(wanted.toTypedArray())
        }
    }

    val listState = rememberScalingLazyListState()
    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
    ) {
        ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
            item {
                ListHeader {
                    Text(
                        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE")),
                        style = MaterialTheme.typography.title3,
                    )
                }
            }
            val running = engine
            if (running != null) {
                item {
                    Chip(
                        onClick = onOpenPlayer,
                        label = { Text("Resume", maxLines = 1) },
                        secondaryLabel = { Text(running.workout.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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

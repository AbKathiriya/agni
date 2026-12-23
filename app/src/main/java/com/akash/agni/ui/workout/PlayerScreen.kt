package com.akash.agni.ui.workout

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.repeatOnLifecycle
import com.akash.agni.data.Exercises
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.workout.DiscardDialog
import com.akash.agni.workout.Summary
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.akash.agni.ui.theme.Agni
import com.akash.agni.ui.components.SectionLabel
import com.akash.agni.ui.components.EmberButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import com.akash.agni.container
import com.akash.agni.data.Block
import com.akash.agni.data.Kind
import com.akash.agni.data.oneDp
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.Muted
import com.akash.agni.ui.components.Ring
import com.akash.agni.ui.components.short
import com.akash.agni.ui.theme.NumberStyle

@Composable
fun PlayerScreen(workoutId: String, onExit: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val vm: PlayerViewModel = viewModel(key = "player_$workoutId") {
        PlayerViewModel(
            c.workout, c.db, createSavedStateHandle(), c.settings.settings.map { it.weightUnit },
            { c.health.latestHeartRate(withinMinutes = 5) }, workoutId,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var choosingSwap by remember { mutableStateOf(false) }
    var videoUrl by remember { mutableStateOf<String?>(null) }

    // Keep the screen on while training.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // Timers store their end time; this only redraws and gives cues, and stops when the screen is hidden.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.tick()
                delay(250)
            }
        }
    }
    LaunchedEffect(state.gone) { if (state.gone) onExit() }
    if (state.gone) return

    state.otherWorkout?.let { title ->
        AlertDialog(
            onDismissRequest = onExit,
            title = { Text(if (state.saveFailed) "$title is not saved yet" else "$title is still going") },
            text = { Text("Save what you did there, then start ${vm.workout.title}?") },
            confirmButton = { TextButton(onClick = { vm.saveOtherAndStart() }) { Text("Save and start") } },
            dismissButton = { TextButton(onClick = onExit) { Text("Not now") } },
        )
        return
    }

    if (state.done) {
        val summary = state.summary
        when {
            summary != null -> SummaryView(vm.workout.title, summary, onExit)
            state.saveFailed -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Not saved yet", style = MaterialTheme.typography.headlineSmall)
                Muted("Your sets are safe on this phone.")
                EmberButton("Try again", vm::retrySave)
                TextButton(onClick = onExit) { Text("Back to today") }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        return
    }

    val s = state.session
    if (s == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    NotificationAsk()

    val block = s.block
    val shownBlock = s.shownBlock
    val setNo = if (s.phase == Phase.REST) s.nextSet else s.set

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("End workout?") },
            text = {
                Text(
                    if (s.setsDone == 0) "Nothing has been logged yet."
                    else "Finish early keeps the ${s.setsDone} " + (if (s.setsDone == 1) "set" else "sets") +
                        " you've done. It counts as complete at half or more."
                )
            },
            confirmButton = { TextButton(onClick = { confirmExit = false; vm.finish() }) { Text("Finish early") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmExit = false; confirmDiscard = true }) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { confirmExit = false }) { Text("Keep going") }
                }
            },
        )
    }
    if (confirmDiscard) DiscardDialog(s.setsDone, onDiscard = vm::discard, onDismiss = { confirmDiscard = false })
    if (choosingSwap) {
        AlertDialog(
            onDismissRequest = { choosingSwap = false },
            title = { Text("Do this instead") },
            text = {
                Column {
                    shownBlock.swaps.forEach { id ->
                        TextButton(onClick = { choosingSwap = false; vm.swap(id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(Exercises.byId.getValue(id).name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosingSwap = false }) { Text("Cancel") } },
        )
    }

    videoUrl?.let { VideoDialog(it, onClose = { videoUrl = null }) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { confirmExit = true }) { Icon(Icons.Rounded.Close, contentDescription = "End workout") }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                Muted("Exercise ${s.blockIndex + 1} of ${s.blocks.size} · ${clock(state.elapsedSec)} elapsed", style = MaterialTheme.typography.bodySmall)
            }
            HeartChip(state.heartRate)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(s.blocks.size) { i ->
                val seg = Modifier.weight(1f).height(5.dp).clip(CircleShape)
                when {
                    i < s.blockIndex -> Box(seg.background(Agni.colors.ember))
                    i == s.blockIndex -> Box(seg.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)))
                    else -> Box(seg.background(MaterialTheme.colorScheme.surfaceVariant))
                }
            }
        }

        DemoMedia(shownBlock, onVideo = { videoUrl = shownBlock.exercise.youtubeUrl })

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (s.phase == Phase.REST) SectionLabel("Up next", color = MaterialTheme.colorScheme.primary)
            Text(shownBlock.exercise.name, style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerTag(if (setNo == 0) "Warm-up set" else "Set $setNo of ${shownBlock.sets}", highlight = true)
                PlayerTag(shownBlock.prescription)
            }
            Muted(shownBlock.exercise.muscles, style = MaterialTheme.typography.bodySmall)
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                shownBlock.exercise.cues.forEach { cue ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                        Text(cue, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val hint = if (setNo == 0) "One light set first. It does not count." else state.hint
            if (hint != null) {
                Row(
                    Modifier.padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(Agni.colors.gold.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lightbulb, null, tint = Agni.colors.gold, modifier = Modifier.size(18.dp))
                    Text(hint, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (shownBlock.swaps.isNotEmpty()) {
            OutlinedButton(onClick = { choosingSwap = true }, shape = CircleShape) { Text("Machine is busy") }
        }

        when {
            s.phase == Phase.REST -> RestPanel(state, s, vm)
            block.kind == Kind.REPS -> RepsPanel(s, vm)
            else -> TimedPanel(state, s, vm, block)
        }
        if (s.sets.isNotEmpty()) {
            TextButton(onClick = vm::undoLastSet, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Undo last set") }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = vm::previousExercise, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous exercise")
            }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Agni.colors.ember)
                    .clickable(role = Role.Button, onClickLabel = if (s.isPaused) "Resume" else "Pause", onClick = vm::togglePause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (s.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (s.isPaused) "Resume" else "Pause",
                    tint = Agni.colors.onEmber, modifier = Modifier.size(32.dp),
                )
            }
            FilledTonalIconButton(onClick = vm::skipExercise, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Skip exercise")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HeartChip(bpm: Int?) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(bpm?.toString() ?: "—", style = MaterialTheme.typography.titleSmall)
            Text(" bpm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DemoMedia(block: Block, onVideo: () -> Unit) {
    val frames = block.exercise.frames
    var frame by remember(block.exerciseId) { mutableIntStateOf(0) }
    // Alternate start and end position photos so the movement reads like a slow animation.
    LaunchedEffect(block.exerciseId) {
        if (frames.size > 1) while (true) {
            delay(1100)
            frame = (frame + 1) % frames.size
        }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (frames.isEmpty()) {
            Icon(Icons.Rounded.PlayCircle, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Crossfade(targetState = frame, animationSpec = tween(350), label = "exercise frames") { i ->
                AsyncImage(
                    model = frames[i],
                    contentDescription = "${block.exercise.name}, " + if (i == 0) "start position" else "end position",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))))
        )
        Row(
            Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))
                .clickable(role = Role.Button, onClick = onVideo).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SmartDisplay, null, Modifier.size(18.dp), tint = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("Watch video", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RepsPanel(s: Session, vm: PlayerViewModel) {
    AgniCard(padding = 14.dp) {
        Stepper("Reps", s.reps.toString(), onMinus = { vm.setReps(-1) }, onPlus = { vm.setReps(1) })
        val u by vm.unit.collectAsStateWithLifecycle()
        Stepper("Weight", "${u.fromKg(s.weightKg).oneDp()} ${u.label}", onMinus = { vm.stepWeight(-1) }, onPlus = { vm.stepWeight(1) })
    }
    EmberButton("Done set", vm::completeSet, icon = Icons.Rounded.Check)
}

@Composable
private fun TimedPanel(state: PlayerState, s: Session, vm: PlayerViewModel, block: Block) {
    val intervals = block.intervals != null
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Ring(fraction = if (s.phaseTotalSec > 0) state.secondsLeft.toFloat() / s.phaseTotalSec else 0f, size = 212.dp, stroke = 14.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel(
                    when {
                        intervals -> if (state.hard) "Hard" else "Easy"
                        block.kind == Kind.CARDIO -> "Keep moving"
                        block.perSide && state.secondsLeft <= block.seconds -> "Switch sides"
                        else -> "Hold"
                    }
                )
                Text(
                    clock(if (intervals) state.partSecondsLeft else state.secondsLeft),
                    style = NumberStyle.copy(fontSize = 52.sp, lineHeight = 56.sp),
                )
                if (intervals) Muted("${clock(state.secondsLeft)} in all", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    OutlinedButton(onClick = vm::completeSet, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text(if (block.kind == Kind.CARDIO) "Finish this block" else "Done")
    }
}

@Composable
private fun RestPanel(state: PlayerState, s: Session, vm: PlayerViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Ring(
            fraction = if (s.phaseTotalSec > 0) state.secondsLeft.toFloat() / s.phaseTotalSec else 0f, size = 212.dp, stroke = 14.dp,
            color = Agni.colors.protein,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel("Rest")
                Text(clock(state.secondsLeft), style = NumberStyle.copy(fontSize = 52.sp, lineHeight = 56.sp))
            }
        }
    }
    val last = s.sets.lastOrNull()
    if (last != null && last.setIndex > 0 && last.reps > 0) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Muted("How many more could you do?")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..4).forEach { n ->
                    val label = if (n == 4) "4+" else "$n"
                    if (last.rir == n) FilledTonalButton(onClick = { vm.rateLast(n) }) { Text(label) }
                    else OutlinedButton(onClick = { vm.rateLast(n) }) { Text(label) }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { vm.addRest(15) }, modifier = Modifier.weight(1f).height(56.dp), shape = CircleShape) { Text("+15 s") }
        EmberButton("Skip rest", vm::skipRest, Modifier.weight(1f))
    }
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
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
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

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Muted(label, Modifier.weight(1f))
        IconButton(onClick = onMinus, colors = IconButtonDefaults.filledTonalIconButtonColors()) {
            Icon(Icons.Rounded.Remove, contentDescription = "Less $label")
        }
        Text(value, Modifier.width(110.dp), style = NumberStyle.copy(fontSize = 26.sp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = onPlus, colors = IconButtonDefaults.filledTonalIconButtonColors()) {
            Icon(Icons.Rounded.Add, contentDescription = "More $label")
        }
    }
}

@Composable
private fun SummaryView(title: String, summary: Summary, onExit: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ring(1f, 120.dp, 10.dp) {
            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        }
        Text(if (summary.completed) "Workout done" else "Workout saved", style = MaterialTheme.typography.headlineLarge)
        Muted(title)
        if (summary.xp > 0) Text("+${summary.xp} XP", style = NumberStyle.copy(fontSize = 40.sp), color = Agni.colors.gold)
        AgniCard(Modifier.fillMaxWidth()) {
            com.akash.agni.ui.components.KeyValue("Time", "${summary.minutes} min")
            com.akash.agni.ui.components.KeyValue("Sets", summary.sets.toString())
            com.akash.agni.ui.components.KeyValue("Avg heart rate", summary.avgHr?.let { "$it bpm" } ?: "Syncing from watch")
            com.akash.agni.ui.components.KeyValue("Active calories", summary.kcal?.let { "$it kcal" } ?: "Syncing from watch")
        }
        if (!summary.completed) Muted("Do at least half the sets for it to count toward your streak.")
        EmberButton("Back to today", onExit)
    }
}

@Composable
private fun PlayerTag(text: String, highlight: Boolean = false) {
    Text(
        text,
        Modifier.clip(CircleShape)
            .background(if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge,
        color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun clock(sec: Int): String = "%d:%02d".format(sec.coerceAtLeast(0) / 60, sec.coerceAtLeast(0) % 60)

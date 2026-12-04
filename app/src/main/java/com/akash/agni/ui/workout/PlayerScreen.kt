package com.akash.agni.ui.workout

import androidx.activity.compose.BackHandler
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
        PlayerViewModel(c, context.applicationContext, workoutId)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmExit by remember { mutableStateOf(false) }
    var videoUrl by remember { mutableStateOf<String?>(null) }

    // Keep the screen on while training.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(enabled = s.phase != Phase.DONE) { confirmExit = true }

    if (confirmExit) {
        if (s.setsDone == 0) {
            // Started by mistake: nothing to save, just leave.
            AlertDialog(
                onDismissRequest = { confirmExit = false },
                title = { Text("Leave workout?") },
                text = { Text("Nothing has been logged yet, so nothing will be saved.") },
                confirmButton = { TextButton(onClick = { confirmExit = false; vm.discard(); onExit() }) { Text("Leave") } },
                dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Keep going") } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirmExit = false },
                title = { Text("End workout?") },
                text = {
                    Text(
                        "Save keeps the ${s.setsDone} " + (if (s.setsDone == 1) "set" else "sets") +
                            " you've done (it counts as complete at half or more). Discard deletes this session."
                    )
                },
                confirmButton = { TextButton(onClick = { confirmExit = false; vm.finish() }) { Text("Save and finish") } },
                dismissButton = {
                    Row {
                        TextButton(onClick = { confirmExit = false; vm.discard(); onExit() }) {
                            Text("Discard", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { confirmExit = false }) { Text("Keep going") }
                    }
                },
            )
        }
    }

    videoUrl?.let { VideoDialog(it, onClose = { videoUrl = null }) }

    val summary = s.summary
    if (s.phase == Phase.DONE) {
        if (summary == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            SummaryView(vm.workout.title, summary, onExit)
        }
        return
    }

    val block = vm.block
    val shownBlock = if (s.phase == Phase.REST) vm.blockAt(s.nextBlockIndex) ?: block else block

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { confirmExit = true }) { Icon(Icons.Rounded.Close, contentDescription = "End workout") }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(vm.workout.title, style = MaterialTheme.typography.titleMedium)
                Muted("Exercise ${s.blockIndex + 1} of ${vm.blockCount} · ${clock(s.elapsedSec)} elapsed", style = MaterialTheme.typography.bodySmall)
            }
            HeartChip(s.heartRate)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(vm.blockCount) { i ->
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
            val setNo = if (s.phase == Phase.REST) s.nextSet else s.set
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerTag("Set $setNo of ${shownBlock.sets}", highlight = true)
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
            if (s.phase == Phase.WORK && s.hint != null) {
                Row(
                    Modifier.padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(Agni.colors.gold.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lightbulb, null, tint = Agni.colors.gold, modifier = Modifier.size(18.dp))
                    Text(s.hint!!, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        when {
            s.phase == Phase.REST -> RestPanel(s, vm)
            block.kind == Kind.REPS -> RepsPanel(s, vm)
            else -> TimedPanel(s, vm, block)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = vm::previousExercise, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous exercise")
            }
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(Agni.colors.ember)
                    .clickable(role = Role.Button, onClickLabel = if (s.running) "Pause" else "Resume", onClick = vm::toggleRunning),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (s.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (s.running) "Pause" else "Resume",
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
private fun RepsPanel(s: PlayerState, vm: PlayerViewModel) {
    AgniCard(padding = 14.dp) {
        Stepper("Reps", s.reps.toString(), onMinus = { vm.setReps(-1) }, onPlus = { vm.setReps(1) })
        val u by vm.unit.collectAsStateWithLifecycle()
        Stepper("Weight", "${u.fromKg(s.weightKg).oneDp()} ${u.label}", onMinus = { vm.stepWeight(-1) }, onPlus = { vm.stepWeight(1) })
    }
    EmberButton("Done set", vm::completeSet, icon = Icons.Rounded.Check)
}

@Composable
private fun TimedPanel(s: PlayerState, vm: PlayerViewModel, block: Block) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Ring(fraction = if (s.phaseTotal > 0) s.secondsLeft.toFloat() / s.phaseTotal else 0f, size = 212.dp, stroke = 14.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel(
                    when {
                        block.kind == Kind.CARDIO -> "Keep moving"
                        s.switchSides -> "Switch sides"
                        else -> "Hold"
                    }
                )
                Text(clock(s.secondsLeft), style = NumberStyle.copy(fontSize = 52.sp, lineHeight = 56.sp))
            }
        }
    }
    OutlinedButton(onClick = vm::completeSet, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text(if (block.kind == Kind.CARDIO) "Finish this block" else "Done")
    }
}

@Composable
private fun RestPanel(s: PlayerState, vm: PlayerViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Ring(
            fraction = if (s.phaseTotal > 0) s.secondsLeft.toFloat() / s.phaseTotal else 0f, size = 212.dp, stroke = 14.dp,
            color = Agni.colors.protein,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel("Rest")
                Text(clock(s.secondsLeft), style = NumberStyle.copy(fontSize = 52.sp, lineHeight = 56.sp))
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { vm.addRest(15) }, modifier = Modifier.weight(1f).height(56.dp), shape = CircleShape) { Text("+15 s") }
        EmberButton("Skip rest", vm::skipRest, Modifier.weight(1f))
    }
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

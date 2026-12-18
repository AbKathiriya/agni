package com.akash.agni.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.akash.agni.data.Kind
import com.akash.agni.data.oneDp
import com.akash.agni.wear.workout.Phase
import com.akash.agni.wear.workout.PlayerState
import com.akash.agni.wear.workout.Summary
import com.akash.agni.wear.workout.WorkoutEngine

/** Equipment where a weight stepper makes no sense. */
private val noWeight = setOf("Bodyweight", "Mat", "Bench", "None")

@Composable
fun PlayerScreen(engine: WorkoutEngine, onClose: () -> Unit) {
    val s by engine.state.collectAsStateWithLifecycle()
    var confirmEnd by remember { mutableStateOf(false) }

    Scaffold(timeText = { if (s.phase == Phase.WORK && engine.block.kind == Kind.REPS || s.phase == Phase.DONE) TimeText() }) {
        when {
            s.phase == Phase.DONE -> SummaryScreen(s.summary, onClose)
            confirmEnd -> EndConfirm(
                onSave = { confirmEnd = false; engine.finish() },
                onDiscard = { confirmEnd = false; engine.discard() },
                onCancel = { confirmEnd = false },
            )
            s.phase == Phase.REST -> RestScreen(engine, s, onEnd = { confirmEnd = true })
            engine.block.kind == Kind.REPS -> RepsScreen(engine, s, onEnd = { confirmEnd = true })
            else -> TimedScreen(engine, s, onEnd = { confirmEnd = true })
        }
    }
}

private fun clock(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

@Composable
private fun HeartLine(s: PlayerState) {
    Text(
        (s.heartRate?.let { "♥ $it" } ?: "♥ --") + "  ·  " + clock(s.elapsedSec),
        style = NumberStyle.copy(fontSize = 14.sp),
        color = MaterialTheme.colors.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RepsScreen(engine: WorkoutEngine, s: PlayerState, onEnd: () -> Unit) {
    val b = engine.block
    val ex = b.exercise
    val listState = rememberScalingLazyListState()
    ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
        item { HeartLine(s) }
        item {
            Text(
                ex.name,
                style = MaterialTheme.typography.title2,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            val reps = if (b.repsMax > b.repsMin) "${b.repsMin}–${b.repsMax}" else "${b.repsMin}"
            Text(
                "Set ${s.set} of ${b.sets} · $reps" + if (b.perSide) " / side" else "",
                style = MaterialTheme.typography.caption1,
                color = MaterialTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        engine.hintFor(b)?.let { hint ->
            if (s.set == 1) item {
                Text(
                    hint,
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
        }
        item { Stepper(value = s.reps.toString(), label = "reps", onMinus = { engine.setReps(-1) }, onPlus = { engine.setReps(1) }) }
        if (ex.equipment !in noWeight || s.weightKg > 0) item {
            Stepper(
                value = engine.unit.fromKg(s.weightKg).oneDp(),
                label = engine.unit.label,
                onMinus = { engine.stepWeight(-1) },
                onPlus = { engine.stepWeight(1) },
            )
        }
        item {
            Chip(
                onClick = engine::completeSet,
                label = { Text("Done set", maxLines = 1) },
                colors = ChipDefaults.gradientBackgroundChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = engine::skipExercise,
                label = { Text("Skip exercise", maxLines = 1) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (s.blockIndex > 0) item {
            Chip(
                onClick = engine::previousExercise,
                label = { Text("Previous exercise", maxLines = 1) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = onEnd,
                label = { Text("End workout", maxLines = 1) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Stepper(value: String, label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Button(onClick = onMinus, colors = ButtonDefaults.secondaryButtonColors(), modifier = Modifier.size(ButtonDefaults.SmallButtonSize)) {
            Text("−", fontSize = 20.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
            Text(value, style = NumberStyle.copy(fontSize = 28.sp), maxLines = 1)
            Text(label, style = MaterialTheme.typography.caption3, color = MaterialTheme.colors.onSurfaceVariant)
        }
        Button(onClick = onPlus, colors = ButtonDefaults.secondaryButtonColors(), modifier = Modifier.size(ButtonDefaults.SmallButtonSize)) {
            Text("+", fontSize = 20.sp)
        }
    }
}

/** A countdown ring around the screen edge with the content in the middle. */
@Composable
private fun RingScreen(progress: Float, color: Color, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = progress.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxSize().padding(2.dp),
            startAngle = 270f,
            endAngle = 270f,
            indicatorColor = color,
            trackColor = MaterialTheme.colors.surface,
            strokeWidth = 6.dp,
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) { content() }
    }
}

@Composable
private fun TimedScreen(engine: WorkoutEngine, s: PlayerState, onEnd: () -> Unit) {
    val b = engine.block
    val progress = if (s.phaseTotal > 0) s.secondsLeft.toFloat() / s.phaseTotal else 0f
    RingScreen(progress, MaterialTheme.colors.secondary) {
        Text(
            (s.heartRate?.let { "♥ $it" } ?: "♥ --"),
            style = NumberStyle.copy(fontSize = 13.sp),
            color = MaterialTheme.colors.primary,
        )
        Text(
            b.exercise.name,
            style = MaterialTheme.typography.title3,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(clock(s.secondsLeft), style = NumberStyle.copy(fontSize = 40.sp))
        Text(
            when {
                s.switchSides -> "Switch sides"
                b.kind == Kind.CARDIO -> b.exercise.muscles
                else -> "Set ${s.set} of ${b.sets}"
            },
            style = MaterialTheme.typography.caption2,
            color = if (s.switchSides) MaterialTheme.colors.secondary else MaterialTheme.colors.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactChip(
                onClick = engine::toggleRunning,
                label = { Text(if (s.running) "Pause" else "Go") },
                colors = ChipDefaults.secondaryChipColors(),
            )
            CompactChip(
                onClick = engine::completeSet,
                label = { Text("Done") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
        CompactChip(
            onClick = onEnd,
            label = { Text("End") },
            colors = ChipDefaults.childChipColors(),
        )
    }
}

@Composable
private fun RestScreen(engine: WorkoutEngine, s: PlayerState, onEnd: () -> Unit) {
    val next = engine.blockAt(s.nextBlockIndex)
    val progress = if (s.phaseTotal > 0) s.secondsLeft.toFloat() / s.phaseTotal else 0f
    RingScreen(progress, MaterialTheme.colors.primary) {
        Text(
            "Rest" + (s.heartRate?.let { "  ♥ $it" } ?: ""),
            style = MaterialTheme.typography.caption1,
            color = MaterialTheme.colors.primary,
        )
        Text(clock(s.secondsLeft), style = NumberStyle.copy(fontSize = 44.sp))
        if (next != null) {
            Text(
                "Next: ${next.exercise.name}",
                style = MaterialTheme.typography.caption2,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (next.kind == Kind.CARDIO) next.prescription else "Set ${s.nextSet} of ${next.sets}",
                style = MaterialTheme.typography.caption3,
                color = MaterialTheme.colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactChip(onClick = { engine.addRest(15) }, label = { Text("+15s") }, colors = ChipDefaults.secondaryChipColors())
            CompactChip(onClick = engine::skipRest, label = { Text("Skip") }, colors = ChipDefaults.primaryChipColors())
        }
        CompactChip(onClick = onEnd, label = { Text("End") }, colors = ChipDefaults.childChipColors())
    }
}

@Composable
private fun EndConfirm(onSave: () -> Unit, onDiscard: () -> Unit, onCancel: () -> Unit) {
    val listState = rememberScalingLazyListState()
    ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
        item {
            Text(
                "End workout?",
                style = MaterialTheme.typography.title3,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = onSave,
                label = { Text("Save and end") },
                colors = ChipDefaults.gradientBackgroundChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = onCancel,
                label = { Text("Keep going") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = onDiscard,
                label = { Text("Discard") },
                secondaryLabel = { Text("Nothing is saved") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SummaryScreen(summary: Summary?, onClose: () -> Unit) {
    val listState = rememberScalingLazyListState()
    ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
        if (summary == null) {
            item { Text("Saving…", style = MaterialTheme.typography.title3) }
            return@ScalingLazyColumn
        }
        item {
            Text(
                when {
                    summary.discarded -> "Discarded"
                    summary.completed -> "Workout done"
                    else -> "Saved"
                },
                style = MaterialTheme.typography.title2,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!summary.discarded) {
            item { Stat("${summary.minutes} min", "${summary.sets} sets") }
            if (summary.avgHr != null) item { Stat("♥ ${summary.avgHr}", "avg" + (summary.maxHr?.let { " · max $it" } ?: "")) }
            if (summary.kcal != null) item { Stat("${summary.kcal}", "kcal total") }
            item {
                Text(
                    if (summary.queued) "Sent to Agni on your phone. It syncs when they're connected."
                    else "Couldn't save for your phone.",
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }
        item {
            Chip(
                onClick = onClose,
                label = { Text("Close") },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(value, style = NumberStyle.copy(fontSize = 26.sp))
        Text(label, style = MaterialTheme.typography.caption3, color = MaterialTheme.colors.onSurfaceVariant)
    }
}

package com.akash.agni.wear.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.akash.agni.data.Block
import com.akash.agni.data.Exercises
import com.akash.agni.data.Kind
import com.akash.agni.data.Load
import com.akash.agni.data.oneDp
import com.akash.agni.player.Phase
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.stepped
import com.akash.agni.wear.workout.Summary
import com.akash.agni.wear.workout.WorkoutService
import com.akash.agni.wear.workout.WorkoutUi
import kotlinx.coroutines.delay

private enum class Overlay { NONE, END, BUSY, REPS_LEFT }

@Composable
fun PlayerScreen(ui: WorkoutUi, onClose: () -> Unit) {
    val s = ui.session
    // Timers are read from the wall clock, so they are right after any sleep.
    val now by produceState(System.currentTimeMillis(), s) {
        while (true) {
            value = System.currentTimeMillis()
            delay(200)
        }
    }
    // An overlay belongs to the set it was opened in.
    var overlay by remember(s.phase, s.blockIndex, s.set) { mutableStateOf(Overlay.NONE) }
    val notice = ui.notice
    val reps = s.shownBlock.kind == Kind.REPS

    Scaffold(timeText = { if (s.phase == Phase.WORK && s.block.kind == Kind.REPS || s.phase == Phase.DONE) TimeText() }) {
        if (overlay != Overlay.NONE) BackHandler { overlay = Overlay.NONE }
        when {
            s.phase == Phase.DONE -> SummaryScreen(ui.summary, onClose)
            notice != null -> AskScreen(notice) { Choice("OK", primary = true) { WorkoutService.dismissNotice() } }
            overlay == Overlay.END -> EndConfirm(onCancel = { overlay = Overlay.NONE })
            overlay == Overlay.BUSY -> SwapScreen(s.shownBlock) { overlay = Overlay.NONE }
            overlay == Overlay.REPS_LEFT -> RepsLeftScreen { overlay = Overlay.NONE }
            s.phase == Phase.REST -> RestScreen(ui, now, onRepsLeft = { overlay = Overlay.REPS_LEFT }, onEnd = { overlay = Overlay.END })
            reps -> RepsScreen(ui, now, onBusy = { overlay = Overlay.BUSY }, onEnd = { overlay = Overlay.END })
            else -> TimedScreen(ui, now, onBusy = { overlay = Overlay.BUSY }, onEnd = { overlay = Overlay.END })
        }
    }
}

private fun clock(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

private fun heart(ui: WorkoutUi) = ui.heartRate?.let { "♥ $it" } ?: if (ui.heartMissing) "No ♥" else "♥ --"

private fun setLabel(set: Int, block: Block) = if (set == 0) "Warm-up set" else "Set $set of ${block.sets}"

@Composable
private fun RepsScreen(ui: WorkoutUi, now: Long, onBusy: () -> Unit, onEnd: () -> Unit) {
    val s = ui.session
    val b = s.block
    val ex = b.exercise
    val listState = rememberScalingLazyListState()
    ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
        item {
            Text(
                heart(ui) + "  ·  " + clock(SessionEngine.elapsedSec(s, now)),
                style = NumberStyle.copy(fontSize = 14.sp),
                color = MaterialTheme.colors.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
            val target = if (b.repsMax > b.repsMin) "${b.repsMin}–${b.repsMax}" else "${b.repsMin}"
            Text(
                setLabel(s.set, b) + " · " + (if (s.set == 0) "light" else target) + if (b.perSide) " / side" else "",
                style = MaterialTheme.typography.caption1,
                color = MaterialTheme.colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val hint = ui.hints[b.exerciseId]?.hint
        if (hint != null && s.set <= 1) item {
            Text(
                hint,
                style = MaterialTheme.typography.caption3,
                color = MaterialTheme.colors.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
        }
        item {
            Stepper(
                value = s.reps.toString(),
                label = "reps",
                onMinus = { WorkoutService.act { x, _ -> SessionEngine.setReps(x, x.reps - 1) } },
                onPlus = { WorkoutService.act { x, _ -> SessionEngine.setReps(x, x.reps + 1) } },
            )
        }
        if (ex.load in listOf(Load.DUMBBELL, Load.MACHINE, Load.CABLE) || s.weightKg > 0) item {
            Stepper(
                value = ui.unit.fromKg(s.weightKg).oneDp(),
                label = ui.unit.label,
                onMinus = { WorkoutService.act { x, _ -> SessionEngine.setWeight(x, ui.unit.stepped(x.weightKg, -1)) } },
                onPlus = { WorkoutService.act { x, _ -> SessionEngine.setWeight(x, ui.unit.stepped(x.weightKg, 1)) } },
            )
        }
        Choice("Done set", primary = true) { WorkoutService.act { x, at -> SessionEngine.completeSet(x, at) } }
        if (b.swaps.isNotEmpty()) Choice("Busy?") { onBusy() }
        Choice("Skip exercise") { WorkoutService.act(SessionEngine::skipExercise) }
        if (s.blockIndex > 0) Choice("Previous exercise") { WorkoutService.act(SessionEngine::previousExercise) }
        Choice("End workout") { onEnd() }
    }
}

@Composable
private fun SwapScreen(block: Block, onDone: () -> Unit) {
    AskScreen("Use instead of ${block.exercise.name}") {
        block.swaps.mapNotNull { Exercises.byId[it] }.forEach { e ->
            Choice(e.name, secondary = e.equipment) {
                WorkoutService.swap(e.id)
                onDone()
            }
        }
        Choice("Keep it") { onDone() }
    }
}

/** "Reps in reserve" for the set just done; the coach uses it for the next weight. */
@Composable
private fun RepsLeftScreen(onDone: () -> Unit) {
    AskScreen("How many more could you do?") {
        (0..4).forEach { n ->
            Choice(if (n == 4) "4 or more" else "$n") {
                WorkoutService.act { x, _ -> SessionEngine.rateLast(x, n) }
                onDone()
            }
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
private fun TimedScreen(ui: WorkoutUi, now: Long, onBusy: () -> Unit, onEnd: () -> Unit) {
    val s = ui.session
    val b = s.block
    val left = SessionEngine.secondsLeft(s, now)
    val progress = if (s.phaseTotalSec > 0) left.toFloat() / s.phaseTotalSec else 0f
    val hard = SessionEngine.isHard(s, now)
    val otherSide = b.kind == Kind.TIMED && b.perSide && left <= b.seconds
    val intervals = b.intervals != null
    RingScreen(progress, if (hard) MaterialTheme.colors.primary else MaterialTheme.colors.secondary) {
        Text(heart(ui), style = NumberStyle.copy(fontSize = 13.sp), color = MaterialTheme.colors.primary)
        Text(
            b.exercise.name,
            style = MaterialTheme.typography.title3,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(clock(left), style = NumberStyle.copy(fontSize = 40.sp))
        Text(
            when {
                intervals -> (if (hard) "Hard " else "Easy ") + clock(SessionEngine.partSecondsLeft(s, now))
                otherSide -> "Other side"
                b.kind == Kind.CARDIO -> b.exercise.muscles
                else -> setLabel(s.set, b)
            },
            style = if (intervals) MaterialTheme.typography.title3 else MaterialTheme.typography.caption2,
            color = if (hard || otherSide) MaterialTheme.colors.secondary else MaterialTheme.colors.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactChip(
                onClick = { WorkoutService.act(SessionEngine::togglePause) },
                label = { Text(if (s.isPaused) "Go" else "Pause") },
                colors = ChipDefaults.secondaryChipColors(),
            )
            CompactChip(
                onClick = { WorkoutService.act { x, at -> SessionEngine.completeSet(x, at) } },
                label = { Text("Done") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (b.swaps.isNotEmpty()) {
                CompactChip(onClick = onBusy, label = { Text("Busy?") }, colors = ChipDefaults.childChipColors())
            }
            CompactChip(onClick = onEnd, label = { Text("End") }, colors = ChipDefaults.childChipColors())
        }
    }
}

@Composable
private fun RestScreen(ui: WorkoutUi, now: Long, onRepsLeft: () -> Unit, onEnd: () -> Unit) {
    val s = ui.session
    val next = s.shownBlock
    val left = SessionEngine.secondsLeft(s, now)
    val progress = if (s.phaseTotalSec > 0) left.toFloat() / s.phaseTotalSec else 0f
    // Only for a real rep set that was just done, until answered.
    val askRepsLeft = s.sets.lastOrNull()?.let {
        it.setIndex > 0 && it.rir == null && s.blocks[it.blockIndex].kind == Kind.REPS
    } == true
    RingScreen(progress, MaterialTheme.colors.primary) {
        Text(
            "Rest" + (ui.heartRate?.let { "  ♥ $it" } ?: ""),
            style = MaterialTheme.typography.caption1,
            color = MaterialTheme.colors.primary,
        )
        Text(clock(left), style = NumberStyle.copy(fontSize = 44.sp))
        Text(
            "Next: ${next.exercise.name}",
            style = MaterialTheme.typography.caption2,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (next.kind == Kind.CARDIO) next.prescription else setLabel(s.nextSet, next),
            style = MaterialTheme.typography.caption3,
            color = MaterialTheme.colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactChip(
                onClick = { WorkoutService.act { x, at -> SessionEngine.addRest(x, 15, at) } },
                label = { Text("+15s") },
                colors = ChipDefaults.secondaryChipColors(),
            )
            CompactChip(
                onClick = { WorkoutService.act(SessionEngine::skipRest) },
                label = { Text("Skip") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (askRepsLeft) {
                CompactChip(onClick = onRepsLeft, label = { Text("How many more?") }, colors = ChipDefaults.childChipColors())
            }
            CompactChip(onClick = onEnd, label = { Text("End") }, colors = ChipDefaults.childChipColors())
        }
    }
}

@Composable
private fun EndConfirm(onCancel: () -> Unit) {
    AskScreen("End workout?") {
        Choice("Save and end", primary = true) { WorkoutService.act(SessionEngine::finish) }
        Choice("Keep going") { onCancel() }
        Choice("Discard", secondary = "Nothing is saved") { WorkoutService.discard() }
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
                    summary.discarded -> "Nothing saved"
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
                    if (summary.kept) "Kept on your watch until your phone has it."
                    else "Couldn't store it. Open Agni again to retry.",
                    style = MaterialTheme.typography.caption3,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }
        Choice("Close", primary = true) { onClose() }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(value, style = NumberStyle.copy(fontSize = 26.sp))
        Text(label, style = MaterialTheme.typography.caption3, color = MaterialTheme.colors.onSurfaceVariant)
    }
}

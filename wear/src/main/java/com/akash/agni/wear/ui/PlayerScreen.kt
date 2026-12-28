package com.akash.agni.wear.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.akash.agni.data.Block
import com.akash.agni.data.Exercises
import com.akash.agni.data.Feels
import com.akash.agni.data.Kind
import com.akash.agni.data.oneDp
import com.akash.agni.player.Phase
import com.akash.agni.player.SessionEngine
import com.akash.agni.player.stepped
import com.akash.agni.wear.workout.Summary
import com.akash.agni.wear.workout.WorkoutService
import com.akash.agni.wear.workout.WorkoutUi
import kotlinx.coroutines.delay

enum class Overlay { NONE, END, BUSY, REPS_LEFT, ADJUST }

/** What the buttons of the player do. */
interface PlayerActions {
    fun done() {}
    fun reps(by: Int) {}
    fun weight(steps: Int) {}
    fun addRest() {}
    fun skipRest() {}
    fun togglePause() {}
    fun skipExercise() {}
    fun previousExercise() {}
    fun undoLastSet() {}
    fun swap(exerciseId: String) {}
    fun rate(repsLeft: Int) {}
    fun finish() {}
    fun discard() {}
    fun dismissNotice() {}
    fun close() {}
}

private class ServiceActions(private val ui: WorkoutUi, private val onClose: () -> Unit) : PlayerActions {
    override fun done() = WorkoutService.act { x, at -> SessionEngine.completeSet(x, at) }
    override fun reps(by: Int) = WorkoutService.act { x, _ -> SessionEngine.setReps(x, x.reps + by) }
    override fun weight(steps: Int) =
        WorkoutService.act { x, _ -> SessionEngine.setWeight(x, ui.unit.stepped(x.weightKg, steps)) }
    override fun addRest() = WorkoutService.act { x, at -> SessionEngine.addRest(x, 15, at) }
    override fun skipRest() = WorkoutService.act(SessionEngine::skipRest)
    override fun togglePause() = WorkoutService.act(SessionEngine::togglePause)
    override fun skipExercise() = WorkoutService.act(SessionEngine::skipExercise)
    override fun previousExercise() = WorkoutService.act(SessionEngine::previousExercise)
    override fun undoLastSet() = WorkoutService.act(SessionEngine::undoLastSet)
    override fun swap(exerciseId: String) = WorkoutService.swap(exerciseId)
    override fun rate(repsLeft: Int) = WorkoutService.act { x, _ -> SessionEngine.rateLast(x, repsLeft) }
    override fun finish() = WorkoutService.act(SessionEngine::finish)
    override fun discard() = WorkoutService.discard()
    override fun dismissNotice() = WorkoutService.dismissNotice()
    override fun close() = onClose()
}

@Composable
fun PlayerScreen(ui: WorkoutUi, onClose: () -> Unit) {
    val s = ui.session
    val dimmed = LocalDimmed.current
    // Timers are read from the wall clock, so they are right after any sleep. Nothing ticks while dimmed.
    val now by produceState(System.currentTimeMillis(), s, dimmed) {
        value = System.currentTimeMillis()
        // A new value only when a second on screen changes: a screen that redraws five times a second is
        // never quiet for TalkBack (or for the smoke test).
        while (!dimmed && s.phaseEndsAt != null) {
            delay(200)
            val time = System.currentTimeMillis()
            if (SessionEngine.secondsLeft(s, time) != SessionEngine.secondsLeft(s, value)) value = time
        }
    }
    val actions = remember(ui, onClose) { ServiceActions(ui, onClose) }
    PlayerContent(ui, now, actions)
}

@Composable
fun PlayerContent(
    ui: WorkoutUi,
    now: Long,
    actions: PlayerActions,
    initial: Overlay = Overlay.NONE,
    uptime: () -> Long = SystemClock::uptimeMillis,
) {
    val s = ui.session
    val guard = remember { TapGuard() }
    guard.shows(Triple(s.phase, s.blockIndex, s.set), uptime())
    val act = object : PlayerActions by actions {
        override fun done() {
            if (guard.open(uptime())) actions.done()
        }

        override fun skipRest() {
            if (guard.open(uptime())) actions.skipRest()
        }

        override fun addRest() {
            if (guard.open(uptime())) actions.addRest()
        }
    }
    // An overlay belongs to the set it was opened in.
    var overlay by remember(s.phase, s.blockIndex, s.set) { mutableStateOf(initial) }
    val close = { overlay = Overlay.NONE }
    val notice = ui.notice
    AgniWearTheme(dayKindOf(s.planValue)) {
        Box(Modifier.fillMaxSize().background(WatchColors.Night)) {
            if (overlay != Overlay.NONE) BackHandler(onBack = close)
            when {
                // A discarded workout keeps the phase it was left in, so the summary decides first.
                ui.summary != null || s.phase == Phase.DONE -> SummaryScreen(ui.summary, act)
                notice != null -> AskScreen(notice) { Choice("OK", primary = true) { act.dismissNotice() } }
                overlay == Overlay.END -> EndConfirm(act, close)
                overlay == Overlay.BUSY -> SwapScreen(s.shownBlock, act, close)
                overlay == Overlay.REPS_LEFT -> RepsLeftScreen(act, close)
                overlay == Overlay.ADJUST -> AdjustScreen(ui, act, close)
                s.phase == Phase.REST -> RestScreen(ui, now, act) { overlay = it }
                s.shownBlock.kind == Kind.REPS -> RepsScreen(ui, act) { overlay = it }
                else -> TimedScreen(ui, now, act) { overlay = it }
            }
        }
    }
}

private fun heartText(ui: WorkoutUi) = ui.heartRate?.toString() ?: if (ui.heartMissing) "off" else "--"

/** The heart rate, and what else belongs on the top line. */
@Composable
private fun HeartLine(ui: WorkoutUi, color: Color, rest: String? = null) {
    Row(
        Modifier.clearAndSetSemantics {
            val heart = ui.heartRate?.let { "Heart rate $it" } ?: "No heart rate"
            contentDescription = if (rest == null) heart else "$heart. $rest"
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Heart(color, 14.dp)
        Spacer(Modifier.width(3.dp))
        Text(
            heartText(ui) + if (rest != null) "  ·  $rest" else "",
            style = WatchType.text(14.sp, 700),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun RepsScreen(ui: WorkoutUi, act: PlayerActions, open: (Overlay) -> Unit) {
    val s = ui.session
    val b = s.block
    val hue = dayKindOf(s.planValue).hue
    val weight = if (usesWeight(b, s.weightKg)) weightLabel(s.weightKg, ui.unit) else null
    HeroPage(
        onStep = act::reps,
        more = {
            Feels.byId[b.exerciseId]?.let { FeelBlock(it) }
            val hint = ui.hints[b.exerciseId]?.hint
            if (hint != null) Text(hint, style = WatchType.text(14.sp, 500), color = WatchColors.Genda)
            Text(targetLabel(s.set, b), style = WatchType.text(14.sp, 500), color = WatchColors.Lilac)
            PillButton("Change reps or weight", { open(Overlay.ADJUST) }, Modifier.fillMaxWidth())
            if (b.swaps.isNotEmpty()) PillButton("Busy?", { open(Overlay.BUSY) }, Modifier.fillMaxWidth())
            if (s.sets.isNotEmpty()) PillButton("Undo last set", { act.undoLastSet() }, Modifier.fillMaxWidth())
            PillButton("Skip exercise", { act.skipExercise() }, Modifier.fillMaxWidth())
            if (s.blockIndex > 0) PillButton("Previous exercise", { act.previousExercise() }, Modifier.fillMaxWidth())
            PillButton("End workout", { open(Overlay.END) }, Modifier.fillMaxWidth())
        },
    ) { screen ->
        // A small watch with large text: give the number the room that the weight button can spare.
        val tight = screen < 210.dp && LocalDensity.current.fontScale > 1.1f
        Column(
            Modifier.fillMaxSize().padding(top = screen * .045f, bottom = if (tight) 54.dp else 58.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val set = setLabel(s.set, b).replace(" of ", "/")
            HeartLine(ui, hue, if (tight) set.removePrefix("Set ") else set)
            FitText(
                b.exercise.name,
                WatchType.text(17.sp, 700),
                Modifier.fillMaxWidth().padding(horizontal = screen * .13f).heightIn(max = screen * .22f),
                maxLines = 2,
            )
            // Small watches and large text keep the room for the number; there it is one swipe up.
            if (screen >= 210.dp && LocalDensity.current.fontScale <= 1.1f) Feels.byId[b.exerciseId]?.let {
                FitText(
                    "Feel: " + it.feel.replaceFirstChar(Char::lowercase),
                    WatchType.text(15.sp, 600),
                    Modifier.fillMaxWidth().padding(horizontal = screen * .1f),
                    WatchColors.Lilac,
                    13.sp,
                )
            }
            FitText(
                "${s.reps}",
                WatchType.poster(92.sp),
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp)
                    .clickable(onClickLabel = "Change reps or weight", role = Role.Button) { open(Overlay.ADJUST) }
                    .clearAndSetSemantics {
                        contentDescription = "${s.reps} reps"
                        customActions = listOf(
                            CustomAccessibilityAction("One more rep") { act.reps(1); true },
                            CustomAccessibilityAction("One rep fewer") { act.reps(-1); true },
                        )
                    },
                minSize = 20.sp,
            )
            Box(
                Modifier.heightIn(min = if (tight) 30.dp else 40.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClickLabel = "Change reps or weight", role = Role.Button) { open(Overlay.ADJUST) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (weight != null) "reps · $weight" else if (b.perSide) "reps each side" else "reps",
                    style = WatchType.text(18.sp, 700),
                    color = WatchColors.White,
                    maxLines = 1,
                )
            }
        }
        MainButton("Set done", hue, WatchColors.Ink) { act.done() }
    }
}

/** Reps and weight with buttons; the bezel changes the one that was touched last. */
@Composable
private fun AdjustScreen(ui: WorkoutUi, act: PlayerActions, onDone: () -> Unit) {
    val s = ui.session
    val hasWeight = usesWeight(s.block, s.weightKg)
    var onWeight by remember { mutableStateOf(hasWeight) }
    HeroPage(onStep = { if (onWeight) act.weight(it) else act.reps(it) }) { screen ->
        Column(
            Modifier.fillMaxSize().padding(start = screen * .14f, end = screen * .14f, top = screen * .06f, bottom = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(screen * .025f, Alignment.CenterVertically),
        ) {
            StepRow(
                "${s.reps}", "reps", !onWeight, "Fewer reps", "More reps",
                onSelect = { onWeight = false }, onStep = { onWeight = false; act.reps(it) },
            )
            if (hasWeight) {
                StepRow(
                    ui.unit.fromKg(s.weightKg).oneDp(),
                    ui.unit.label, onWeight, "Less weight", "More weight",
                    onSelect = { onWeight = true }, onStep = { onWeight = true; act.weight(it) },
                )
            }
        }
        MainButton("OK", WatchColors.NightCard, WatchColors.White, onDone)
    }
}

@Composable
private fun StepRow(
    value: String,
    unit: String,
    selected: Boolean,
    less: String,
    more: String,
    onSelect: () -> Unit,
    onStep: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundStep("−", less) { onStep(-1) }
        Column(
            Modifier.weight(1f).clickable(onClickLabel = "Change with the bezel", onClick = onSelect)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val color = if (selected) WatchColors.Genda else WatchColors.White
            FitText(value, WatchType.poster(40.sp), Modifier.fillMaxWidth().height(40.dp), color, 22.sp)
            Text(unit, style = WatchType.text(14.sp, 600), color = WatchColors.Lilac, maxLines = 1)
        }
        RoundStep("+", more) { onStep(1) }
    }
}

@Composable
private fun RoundStep(sign: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(WatchColors.NightCard)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, style = WatchType.text(26.sp, 700), color = WatchColors.White)
    }
}

/** A ring around the screen edge for the time that is left. */
@Composable
private fun Ring(progress: Float, color: Color, track: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val stroke = 8.dp.toPx()
        val inset = 3.dp.toPx() + stroke / 2
        val arc = Size(size.width - inset * 2, size.height - inset * 2)
        val corner = Offset(inset, inset)
        drawArc(track, 0f, 360f, false, corner, arc, style = Stroke(stroke))
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, corner, arc, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

private fun spoken(sec: Int): String =
    listOfNotNull((sec / 60).takeIf { it > 0 }?.let { "$it min" }, "${sec % 60} seconds left").joinToString(" ")

@Composable
private fun Countdown(left: Int, color: Color, modifier: Modifier) {
    FitText(
        clock(left),
        WatchType.poster(82.sp),
        modifier.clearAndSetSemantics { contentDescription = spoken(left) },
        color,
        30.sp,
    )
}

@Composable
private fun TwoButtons(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(.6f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
}

@Composable
private fun RestScreen(ui: WorkoutUi, now: Long, act: PlayerActions, open: (Overlay) -> Unit) {
    val s = ui.session
    val next = s.shownBlock
    val left = SessionEngine.secondsLeft(s, now)
    val progress = if (s.phaseTotalSec > 0) left.toFloat() / s.phaseTotalSec else 0f
    val hue = dayKindOf(s.planValue).hue
    // Only for a real rep set that was just done, until answered.
    val askRepsLeft = s.sets.lastOrNull()?.let {
        it.setIndex > 0 && it.rir == null && s.blocks[it.blockIndex].kind == Kind.REPS
    } == true
    val detail = if (next.kind == Kind.CARDIO) next.prescription else {
        setLabel(s.nextSet, next) +
            if (next.kind == Kind.REPS && s.weightKg > 0) " · ${weightLabel(s.weightKg, ui.unit)}" else ""
    }
    HeroPage(
        indicator = false,
        more = {
            if (askRepsLeft) {
                PillButton("How many more could you do?", { open(Overlay.REPS_LEFT) }, Modifier.fillMaxWidth())
            }
            Feels.byId[next.exerciseId]?.let { FeelBlock(it) }
            if (next.swaps.isNotEmpty()) PillButton("Busy?", { open(Overlay.BUSY) }, Modifier.fillMaxWidth())
            PillButton("End workout", { open(Overlay.END) }, Modifier.fillMaxWidth())
        },
    ) { screen ->
        Ring(progress, hue, WatchColors.NightCard)
        Column(
            Modifier.fillMaxSize().padding(top = screen * .095f, bottom = screen * .12f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HeartLine(ui, WatchColors.Lilac, "Rest")
            Countdown(left, WatchColors.White, Modifier.weight(1f).fillMaxWidth().padding(horizontal = screen * .12f))
            FitText(
                "Next: ${next.exercise.name}",
                WatchType.text(16.sp, 600),
                Modifier.fillMaxWidth().padding(horizontal = screen * .11f).heightIn(max = screen * .17f),
                maxLines = 2,
            )
            Text(detail, style = WatchType.text(14.sp, 500), color = WatchColors.Lilac, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            TwoButtons(
                { PillButton("+15 s", { act.addRest() }, it) },
                { PillButton("Skip", { act.skipRest() }, it, hue, WatchColors.Ink) },
            )
        }
    }
}

@Composable
private fun TimedScreen(ui: WorkoutUi, now: Long, act: PlayerActions, open: (Overlay) -> Unit) {
    val s = ui.session
    val b = s.block
    val left = SessionEngine.secondsLeft(s, now)
    val progress = if (s.phaseTotalSec > 0) left.toFloat() / s.phaseTotalSec else 0f
    val hard = SessionEngine.isHard(s, now)
    val otherSide = b.kind == Kind.TIMED && b.perSide && left <= b.seconds
    val hue = dayKindOf(s.planValue).hue
    // The hard part of an interval turns the whole screen bright, so a glance is enough.
    val background = if (hard) WatchColors.Sindoor else WatchColors.Night
    val text = if (hard) WatchColors.Ink else WatchColors.White
    val ring = when {
        hard -> WatchColors.Ink
        b.intervals != null -> WatchColors.Peacock
        else -> hue
    }
    val caption = when {
        s.isPaused -> "Paused"
        b.intervals != null -> (if (hard) "Hard " else "Easy ") + clock(SessionEngine.partSecondsLeft(s, now))
        otherSide -> "Other side"
        b.kind == Kind.CARDIO -> b.exercise.equipment
        else -> setLabel(s.set, b)
    }
    HeroPage(
        modifier = Modifier.background(background),
        indicator = false,
        more = {
            // On the bright interval screen the picture would be lost.
            if (!hard) Feels.byId[b.exerciseId]?.let { FeelBlock(it) }
            if (b.swaps.isNotEmpty()) PillButton("Busy?", { open(Overlay.BUSY) }, Modifier.fillMaxWidth())
            PillButton("Skip exercise", { act.skipExercise() }, Modifier.fillMaxWidth())
            if (s.blockIndex > 0) PillButton("Previous exercise", { act.previousExercise() }, Modifier.fillMaxWidth())
            PillButton("End workout", { open(Overlay.END) }, Modifier.fillMaxWidth())
        },
    ) { screen ->
        Ring(progress, ring, if (hard) Color(0x401C1646) else WatchColors.NightCard)
        Column(
            Modifier.fillMaxSize().padding(top = screen * .09f, bottom = screen * .14f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HeartLine(ui, if (hard) WatchColors.Ink else hue)
            FitText(
                b.exercise.name,
                WatchType.text(17.sp, 700),
                Modifier.fillMaxWidth().padding(horizontal = screen * .13f).heightIn(max = screen * .22f),
                text,
                maxLines = 2,
            )
            Countdown(left, text, Modifier.weight(1f).fillMaxWidth().padding(horizontal = screen * .12f))
            Text(
                caption,
                style = WatchType.text(if (b.intervals != null) 20.sp else 15.sp, 700),
                color = if (hard) WatchColors.Ink else if (otherSide) WatchColors.Genda else WatchColors.Lilac,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = screen * .12f),
            )
            Spacer(Modifier.height(4.dp))
            val button = if (hard) WatchColors.Ink else WatchColors.NightCard
            TwoButtons(
                { PillButton(if (s.isPaused) "Go" else "Pause", { act.togglePause() }, it, button) },
                {
                    PillButton(
                        "Done", { act.done() }, it,
                        if (hard) WatchColors.Ink else hue,
                        if (hard) WatchColors.White else WatchColors.Ink,
                    )
                },
            )
        }
    }
}

@Composable
private fun SwapScreen(block: Block, act: PlayerActions, onDone: () -> Unit) {
    AskScreen("Use instead of ${block.exercise.name}") {
        block.swaps.mapNotNull { Exercises.byId[it] }.forEach { e ->
            Choice(e.name, secondary = e.equipment) {
                act.swap(e.id)
                onDone()
            }
        }
        Choice("Keep it") { onDone() }
    }
}

/** "Reps in reserve" for the set just done; the coach uses it for the next weight. */
@Composable
private fun RepsLeftScreen(act: PlayerActions, onDone: () -> Unit) {
    AskScreen("How many more could you do?") {
        (0..4).forEach { n ->
            Choice(if (n == 4) "4 or more" else "$n") {
                act.rate(n)
                onDone()
            }
        }
    }
}

@Composable
private fun EndConfirm(act: PlayerActions, onCancel: () -> Unit) {
    var confirmDiscard by remember { mutableStateOf(false) }
    AskScreen("End workout?") {
        Choice("Save and end", primary = true) { act.finish() }
        Choice("Keep going") { onCancel() }
        Choice(if (confirmDiscard) "Tap again to discard" else "Discard", secondary = "Nothing is saved") {
            if (confirmDiscard) act.discard()
            confirmDiscard = !confirmDiscard
        }
    }
}

@Composable
private fun SummaryScreen(summary: Summary?, act: PlayerActions) {
    if (summary == null) {
        ListPage("Saving…") {}
        return
    }
    val title = when {
        summary.discarded -> "Nothing saved"
        summary.completed -> "Workout done"
        else -> "Saved"
    }
    ListPage(title, WatchColors.Genda) {
        if (!summary.discarded) {
            item { Stat("${summary.minutes} min", if (summary.sets == 1) "1 set" else "${summary.sets} sets") }
            if (summary.avgHr != null) {
                item { Stat("${summary.avgHr}", "average heart rate" + (summary.maxHr?.let { ", top $it" } ?: "")) }
            }
            if (summary.kcal != null) item { Stat("${summary.kcal}", "kcal in total") }
            item {
                Text(
                    if (summary.kept) "Kept on your watch until your phone has it."
                    else "Could not store it. Open Agni again to retry.",
                    style = WatchType.text(14.sp, 500),
                    color = WatchColors.Lilac,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
        }
        Choice("Close", primary = true) { act.close() }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = WatchType.poster(40.sp), color = WatchColors.White, maxLines = 1)
        Text(label, style = WatchType.text(14.sp, 500), color = WatchColors.Lilac)
    }
}

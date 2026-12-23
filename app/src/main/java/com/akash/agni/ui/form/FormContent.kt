package com.akash.agni.ui.form

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.form.Analysis
import com.akash.agni.form.BodyFrame
import com.akash.agni.form.CAMERA_LIMITS
import com.akash.agni.form.Check
import com.akash.agni.form.Finding
import com.akash.agni.form.Hint
import com.akash.agni.form.Joints
import com.akash.agni.form.Move
import com.akash.agni.form.P
import com.akash.agni.form.Rep
import com.akash.agni.form.Stage
import com.akash.agni.form.Stick
import com.akash.agni.form.toView
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterScaffold
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.StartButton
import com.akash.agni.ui.poster.Stepper

/** Before the camera opens: where to put the phone. */
@Composable
fun SetupContent(move: Move, onBack: () -> Unit, notice: String? = null, onOpen: () -> Unit) {
    val steps = listOfNotNull(
        "Lean the phone against a dumbbell on the floor or on a bench." to null,
        "Stand it about 2.5 m away." to null,
        "Turn side-on to it, with your whole body in the picture." to null,
        if (move.level) "Turn the phone sideways." to "You are longer than you are tall in this move." else null,
        "Ask people who are in the picture first." to null,
    )
    PosterScaffold(
        topBar = { PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", onBack) }) },
        title = { PosterTitle("Set up\nyour phone.", size = 58.sp, maxLines = 2, lineHeight = .9f) },
        text = { Text(move.label + ", one light set. This check is a test.", style = PosterType.strong) },
        floorGap = 24.dp,
        sheetFills = true,
        sheetPadding = PaddingValues(20.dp, 20.dp, 20.dp, 16.dp),
        sheet = {
            if (notice != null) SheetCard { Text(notice, Modifier.padding(16.dp, 14.dp), style = PosterType.strong) }
            steps.forEachIndexed { i, (title, detail) ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(32.dp).background(PosterTheme.colors.mist, CircleShape), Alignment.Center) {
                        Text("${i + 1}", style = PosterType.strong)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = PosterType.row)
                        if (detail != null) Text(detail, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
                    }
                }
            }
            Text(
                "The picture stays on this phone and is not saved.",
                color = PosterTheme.colors.onSheetVariant, style = PosterType.detail,
            )
        },
        bottomBar = { Bottom { StartButton("Open camera", onOpen, Modifier.fillMaxWidth()) } },
    )
}

@Composable
private fun Bottom(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(PosterTheme.colors.sheet).navigationBarsPadding().padding(20.dp, 8.dp, 20.dp, 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** The camera is not allowed. */
@Composable
fun DeniedContent(onBack: () -> Unit, onAllow: () -> Unit, onSettings: () -> Unit) {
    PosterScaffold(
        topBar = { PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", onBack) }) },
        title = { PosterTitle("The camera\nis off.", size = 58.sp, maxLines = 2, lineHeight = .9f) },
        text = {
            Text(
                "The check needs the camera to see you. The picture stays on this phone and is not saved.",
                style = PosterType.strong,
            )
        },
        floorGap = 8.dp,
        sheetFills = true,
        sheet = {
            Text(
                "If your phone does not ask again, allow the camera in the app's settings.",
                style = PosterType.row,
            )
        },
        bottomBar = {
            Bottom {
                PillButton("Allow the camera", onAllow, Modifier.fillMaxWidth())
                PillButton("Open app settings", onSettings, Modifier.fillMaxWidth(), PillStyle.Mist)
            }
        },
    )
}

/** Colors of the live view: a night poster, so that the big text reads from 2.5 m. */
private val Night = Color(0xFF1F1950)
private val Panel = PosterColors.Night

class LiveActions(
    val close: () -> Unit,
    val voice: () -> Unit,
    val switch: () -> Unit,
    val startNow: () -> Unit,
    val finish: () -> Unit,
)

/** The camera picture with your outline, the count, and one thing to do. [camera] fills the picture. */
@Composable
fun LiveContent(ui: FormUi, voiceOn: Boolean, actions: LiveActions, camera: @Composable (Modifier) -> Unit) {
    // The picture's color shows behind the panel's round corners.
    BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
        val wide = maxWidth > maxHeight
        val picture: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier.background(Night).clipToBounds()) {
                camera(Modifier.fillMaxSize())
                ui.frame?.let { Outline(it, ui.turn, ui.front, Modifier.fillMaxSize()) }
                LiveTop(ui, voiceOn, actions)
                if (ui.live.stage == Stage.COUNTDOWN) {
                    Text(
                        "${ui.live.countdown}",
                        Modifier.align(Alignment.Center), color = Color.White, style = PosterType.poster(200.sp, .9f),
                    )
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                picture(Modifier.weight(1f).fillMaxHeight())
                LivePanel(ui, actions, Modifier.width(280.dp).fillMaxHeight().statusBarsPadding())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                picture(Modifier.weight(1f).fillMaxWidth())
                LivePanel(ui, actions, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun LiveTop(ui: FormUi, voiceOn: Boolean, actions: LiveActions) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(PosterIcons.Close, "Stop the check", actions.close, tint = Color.White)
            Text("Form check", Modifier.weight(1f), color = Color.White, style = PosterType.strong, textAlign = TextAlign.Center)
            RoundIconButton(
                PosterIcons.Voice, if (voiceOn) "Voice is on" else "Voice is off", actions.voice,
                tint = if (voiceOn) Color.White else Color.White.copy(alpha = .4f),
            )
        }
        val stage = ui.live.stage
        if (stage == Stage.RECORDING) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.Bottom) {
                Text("${ui.live.count}", color = Color.White, style = PosterType.poster(130.sp, .9f))
                Text(
                    if (ui.move.hold) "seconds" else if (ui.live.count == 1) "rep" else "reps",
                    Modifier.padding(start = 8.dp, bottom = 16.dp), color = Color.White, style = PosterType.heading,
                )
            }
        }
        // What is wrong with the picture, large enough to read from where you stand.
        if (ui.live.hint != Hint.OK && stage != Stage.DONE && ui.frame != null) {
            Text(
                ui.live.hint.text,
                Modifier.padding(12.dp).background(PosterColors.Genda, RoundedCornerShape(20.dp)).padding(16.dp, 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                color = PosterColors.Ink, style = PosterType.poster(40.sp, 1f),
            )
        }
    }
}

@Composable
private fun LivePanel(ui: FormUi, actions: LiveActions, modifier: Modifier) {
    Column(
        modifier.background(Panel, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp, 20.dp, 20.dp, 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (ui.cameraFailed) {
            Text("No picture.", color = PosterColors.Genda, style = PosterType.poster(46.sp, .95f))
            Text("I could not read the camera. Close other camera apps, or switch cameras.", color = Color.White, style = PosterType.row)
        } else {
            Text(
                ui.live.title, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = PosterColors.Genda, style = PosterType.poster(46.sp, .95f),
            )
            if (ui.live.line.isNotEmpty()) Text(ui.live.line, color = Color.White, style = PosterType.row)
        }
        Text("The picture stays on this phone and is not saved.", color = PosterColors.Lilac, style = PosterType.detail)
        if (ui.live.stage == Stage.FRAMING) {
            if (!ui.cameraFailed) {
                PillButton("Start the countdown", actions.startNow, Modifier.fillMaxWidth(), PillStyle.Accent)
            }
            PillButton(
                if (ui.front) "Use the back camera" else "Use the front camera", actions.switch,
                Modifier.fillMaxWidth(), PillStyle.Soft,
            )
        } else {
            PillButton("Stop", actions.finish, Modifier.fillMaxWidth(), PillStyle.Soft)
        }
    }
}

private val BONES = listOf(
    Joints.SHOULDER to Joints.ELBOW, Joints.ELBOW to Joints.WRIST, Joints.SHOULDER to Joints.HIP,
    Joints.HIP to Joints.KNEE, Joints.KNEE to Joints.ANKLE, Joints.ANKLE to Joints.TOE,
)

/** The skeleton over the camera picture, on the side that is seen better. */
@Composable
private fun Outline(frame: BodyFrame, turn: Int, mirrored: Boolean, modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = "Your joints, marked on the camera picture" }) {
        if (frame.empty) return@Canvas
        val side = if (BONES.sumOf { frame.points[it.first].seen.toDouble() } >=
            BONES.sumOf { frame.points[it.first + 1].seen.toDouble() }
        ) 0 else 1
        fun at(joint: Int): Offset? {
            val p = frame.points[joint + side]
            if (p.seen < Joints.SEEN) return null
            val v = toView(p.x, p.y, frame.width, turn, mirrored, size.width, size.height)
            return Offset(v.x, v.y)
        }
        val line = 6.dp.toPx()
        for ((a, b) in BONES) {
            val from = at(a) ?: continue
            drawLine(PosterColors.Genda, from, at(b) ?: continue, line, StrokeCap.Round)
        }
        for (j in BONES.flatMap { listOf(it.first, it.second) }.distinct()) {
            val c = at(j) ?: continue
            drawCircle(Panel, line, c)
            drawCircle(PosterColors.Genda, line, c, style = Stroke(line / 2))
        }
    }
}

class ResultActions(
    val back: () -> Unit,
    val again: () -> Unit,
    val setReal: (Int) -> Unit,
    val setRight: (Boolean) -> Unit,
    val save: () -> Unit,
)

/** After the set: what looked good and at most two things to fix, or why it cannot tell. */
@Composable
fun ResultContent(ui: FormUi, backText: String, actions: ResultActions) {
    val a = ui.result ?: return
    val cant = a.cantTell
    val bottom: @Composable () -> Unit = {
        Bottom {
            if (cant == null) {
                PillButton(backText, actions.back, Modifier.fillMaxWidth())
            } else {
                PillButton("Try again", actions.again, Modifier.fillMaxWidth())
                PillButton(backText, actions.back, Modifier.fillMaxWidth(), PillStyle.Mist)
            }
        }
    }
    val top: @Composable () -> Unit = {
        PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", actions.back) })
    }
    if (cant != null) {
        PosterScaffold(
            topBar = top,
            title = { PosterTitle(cant.title, size = 58.sp, maxLines = 3, lineHeight = .9f) },
            text = {
                Text(
                    if (a.move.hold && cant == com.akash.agni.form.CantTell.NO_REPS) {
                        "Hold the plank on your toes, with your knees off the floor."
                    } else {
                        cant.detail
                    },
                    style = PosterType.strong,
                )
            },
            floorGap = 8.dp,
            sheetFills = true,
            sheet = { Text("Nothing is judged from this recording.", style = PosterType.row) },
            bottomBar = bottom,
        )
        return
    }
    val shown = worstRep(a)
    PosterScaffold(
        topBar = top,
        title = { PosterTitle(headline(a), size = 54.sp, maxLines = 3, lineHeight = .9f) },
        text = {
            val stick = shown?.stick ?: a.holdStick
            if (stick != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(caption(a, shown), Modifier.weight(.4f), style = PosterType.strong)
                    Sketch(stick, a.fixes.firstOrNull()?.check, Modifier.weight(.6f).height(200.dp))
                }
            }
        },
        floorGap = 8.dp,
        sheetFills = true,
        sheetPadding = PaddingValues(20.dp, 22.dp, 20.dp, 16.dp),
        sheetArrangement = Arrangement.spacedBy(14.dp),
        sheet = {
            a.good?.let { Line(true, goodTitle(a, it), it.check.goodDetail) }
            a.fixes.forEach { Line(false, fixTitle(a, it), it.check.cue) }
            SheetCard { Text(CAMERA_LIMITS, Modifier.padding(16.dp, 14.dp), style = PosterType.detail) }
            TestQuestions(ui, actions)
            PillButton("Check again", actions.again, Modifier.fillMaxWidth(), PillStyle.Mist, height = 52.dp)
        },
        bottomBar = bottom,
    )
}

fun headline(a: Analysis): String {
    val first = a.fixes.firstOrNull()?.check
    val second = a.fixes.getOrNull(1)?.check
    return when {
        first == null -> (a.good?.check?.goodTitle ?: "Set done.") + "\nNothing big\nto fix."
        a.good != null -> a.good!!.check.goodTitle + "\n" + first.fixTitle
        second != null -> first.fixTitle + "\n" + second.fixTitle
        else -> first.fixTitle
    }
}

private fun goodTitle(a: Analysis, f: Finding): String =
    if (a.move.hold) "${f.check.title}: ${a.holdSeconds} seconds held"
    else "${f.check.title}: ${a.reps.size - f.reps.size} of ${a.reps.size} reps"

private fun fixTitle(a: Analysis, f: Finding): String =
    if (a.move.hold) "${f.check.title}: most of the ${a.holdSeconds} seconds"
    else "${f.check.title}: ${f.reps.size} of ${a.reps.size} reps"

/** The rep to draw: the first that shows the main fault, else the last. */
private fun worstRep(a: Analysis): Rep? {
    if (a.move.hold) return null
    val number = a.fixes.firstOrNull()?.reps?.firstOrNull()
    return a.reps.firstOrNull { it.number == number } ?: a.reps.lastOrNull()
}

private fun caption(a: Analysis, rep: Rep?): String = when {
    rep == null -> "The lines are you, in the middle of your hold."
    a.move == Move.SHOULDER_PRESS -> "Rep ${rep.number}. The lines are you, at the top."
    else -> "Rep ${rep.number}. The lines are you, at the lowest point."
}

/** The near side of your body as the camera saw it, with a dashed line where your back was meant to be. */
@Composable
private fun Sketch(stick: Stick, fault: Check?, modifier: Modifier) {
    val c = PosterTheme.colors
    val ink = c.field.on
    Canvas(modifier.semantics { contentDescription = "Your position as the camera saw it" }) {
        val points = listOfNotNull(stick.shoulder, stick.elbow, stick.wrist, stick.hip, stick.knee, stick.ankle, stick.toe)
        if (points.size < 2) return@Canvas
        val pad = 14.dp.toPx()
        val left = points.minOf { it.x }
        val top = points.maxOf { it.y }
        val line = 7.dp.toPx()
        val head = line * 4
        val w = (points.maxOf { it.x } - left).coerceAtLeast(.01f)
        val h = (top - points.minOf { it.y }).coerceAtLeast(.01f)
        val k = minOf((size.width - 2 * pad) / w, (size.height - 2 * pad - head) / h)
        val dx = (size.width - w * k) / 2
        val dy = (size.height - h * k + head) / 2
        fun at(p: P) = Offset(dx + (p.x - left) * k, dy + (top - p.y) * k)
        fun bone(a: P?, b: P?) {
            if (a != null && b != null) drawLine(ink, at(a), at(b), line, StrokeCap.Round)
        }
        bone(stick.hip, stick.knee)
        bone(stick.knee, stick.ankle)
        bone(stick.ankle, stick.toe)
        bone(stick.shoulder, stick.hip)
        bone(stick.shoulder, stick.elbow)
        bone(stick.elbow, stick.wrist)
        stick.shoulder?.let { drawCircle(ink, line * 1.6f, at(it) + Offset(0f, -line * 2.4f)) }
        val lean = when (fault) {
            Check.SQUAT_CHEST -> 30.0
            Check.SPLIT_CHEST, Check.PRESS_BACK -> 0.0
            else -> return@Canvas
        }
        val hip = stick.hip ?: return@Canvas
        val sh = stick.shoulder ?: return@Canvas
        val facing = if (stick.toe != null && stick.ankle != null && stick.toe!!.x < stick.ankle!!.x) -1 else 1
        val length = hip.dist(sh) * 1.1f
        val to = P(
            hip.x + facing * length * kotlin.math.sin(Math.toRadians(lean)).toFloat(),
            hip.y + length * kotlin.math.cos(Math.toRadians(lean)).toFloat(),
        )
        drawLine(ink, at(hip), at(to), line / 2, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(line, line)))
    }
}

@Composable
private fun Line(good: Boolean, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(44.dp).background(if (good) Color(0xFFCDEBE8) else Color(0xFFFFD9CF), CircleShape),
            Alignment.Center,
        ) {
            if (good) {
                Icon(PosterIcons.Check, "Good", tint = Color(0xFF0E5C5A))
            } else {
                Text("!", Modifier.semantics { contentDescription = "To fix" }, color = Color(0xFF9C2412), style = PosterType.heading)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = PosterType.strong)
            Text(detail, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
        }
    }
}

/** While the check is a test: your own count and verdict, to see whether it can be trusted. */
@Composable
private fun TestQuestions(ui: FormUi, actions: ResultActions) {
    SheetCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ui.saved) {
                Text("Saved for the test. Thank you.", style = PosterType.strong)
                return@Column
            }
            val hold = ui.move.hold
            Text(if (hold) "Test: how long did you hold?" else "Test: how many reps did you do?", style = PosterType.strong)
            val real = ui.real
            Stepper(
                real?.toString() ?: "?", if (hold) "seconds" else "reps",
                onMinus = { actions.setReal((real ?: 0) - 1) }, onPlus = { actions.setReal((real ?: 0) + 1) },
                minusLabel = "One less", plusLabel = "One more", minusEnabled = real != null && real > 0,
            )
            Spacer(Modifier.height(2.dp))
            Text("Was this right?", style = PosterType.strong)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((label, value) in listOf("Yes" to true, "No" to false)) {
                    PillButton(
                        label, { actions.setRight(value) },
                        Modifier.weight(1f).semantics { selected = ui.right == value },
                        if (ui.right == value) PillStyle.Primary else PillStyle.Soft, height = 52.dp,
                    )
                }
            }
            PillButton("Save", actions.save, Modifier.fillMaxWidth(), height = 52.dp, enabled = real != null && ui.right != null)
        }
    }
}

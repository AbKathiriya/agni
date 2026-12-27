package com.akash.agni.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.ExerciseGuide
import com.akash.agni.data.Exercises
import com.akash.agni.data.Feels
import com.akash.agni.data.Guide
import com.akash.agni.data.WeightUnit
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.figure.Motion
import com.akash.agni.ui.player.Past
import com.akash.agni.ui.player.firstDayWeight
import com.akash.agni.ui.player.learnFirstFor
import com.akash.agni.ui.player.timesDone
import com.akash.agni.ui.poster.BodyMapView
import com.akash.agni.ui.poster.FeelLines
import com.akash.agni.ui.poster.FigureView
import com.akash.agni.ui.poster.FloorTextButton
import com.akash.agni.ui.poster.PosterActions
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterBody
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterScaffold
import com.akash.agni.ui.poster.PosterSlider
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SegmentedTabs
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading
import com.akash.agni.ui.poster.figureBounds
import com.akash.agni.ui.poster.rememberReducedMotion

/** Everything "How to do it" says about one exercise. */
data class GuideUi(
    val exerciseId: String,
    val name: String,
    val cues: List<String>,
    val guide: ExerciseGuide?,
    /** "First day: try 15 to 25 lb.", only before the first time. */
    val firstDay: String?,
    /** An exercise to learn before this one; an offer, never a block. */
    val offerFirst: String?,
    /** Easier or other versions that you can switch to right now. */
    val canUse: Set<String> = emptySet(),
    val painNote: String? = null,
    /** General safety rules of the guide. */
    val safety: List<String> = emptyList(),
)

fun guideUi(
    exerciseId: String,
    guide: Guide,
    history: List<Past>,
    unit: WeightUnit,
    canUse: Set<String> = emptySet(),
    painNote: String? = null,
): GuideUi {
    val e = Exercises.byId[exerciseId]
    val g = guide.exercises[exerciseId]
    return GuideUi(
        exerciseId = exerciseId,
        name = e?.name ?: "Exercise",
        cues = e?.cues.orEmpty(),
        guide = g,
        firstDay = if (timesDone(history, exerciseId) == 0) firstDayWeight(g, unit) else null,
        offerFirst = learnFirstFor(g, history),
        canUse = canUse,
        painNote = painNote,
        safety = guide.safety,
    )
}

/**
 * The poster of one exercise: the figure that you move from start to end, then How, Mistakes and Easier.
 * [action] stays at the bottom of the screen.
 */
@Composable
fun GuideContent(
    ui: GuideUi,
    onBack: () -> Unit,
    onVideo: () -> Unit,
    onUse: (String) -> Unit,
    onOffer: (String) -> Unit,
    topTrailing: @Composable () -> Unit = {},
    action: (@Composable () -> Unit)? = null,
    onCheckForm: (() -> Unit)? = null,
    startTab: Int = 0,
    startT: Float = 1f,
) {
    val c = PosterTheme.colors
    var tab by rememberSaveable(ui.exerciseId) { mutableIntStateOf(startTab) }
    var t by rememberSaveable(ui.exerciseId) { mutableFloatStateOf(startT) }
    var mistake by rememberSaveable(ui.exerciseId) { mutableIntStateOf(0) }
    val motion = remember(ui.exerciseId) { ExercisePoses.motion(ui.exerciseId) }
    val reduced = rememberReducedMotion()
    val wrong = tab == 1 && motion != null && motion.mistakes.isNotEmpty()
    val scrub = motion != null && !motion.loops && !reduced && !wrong

    PosterScaffold(
        topBar = {
            PosterTopBar(leading = { RoundIconButton(PosterIcons.Back, "Back", onBack) }) { topTrailing() }
        },
        title = { PosterTitle(ui.name, size = 54.sp, maxLines = 2, lineHeight = .9f) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.painNote != null) Text(ui.painNote, style = PosterType.strong)
                when {
                    motion == null -> ui.cues.forEach { Text(it, style = PosterType.strong) }
                    wrong -> {
                        RightAndWrong(motion, ui.exerciseId, mistake)
                        if (motion.mistakes.size > 1) Choose(motion, mistake) { mistake = it }
                    }
                    reduced -> StartAndEnd(motion, ui.name)
                    else -> Stage(ui, motion, { t })
                }
            }
        },
        actions = if (!scrub) null else {
            {
                Column {
                    PosterSlider(t, { t = it }, "Move through the rep", Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(motion!!.startLabel, Modifier.weight(1f), style = PosterType.label)
                        Text(motion.endLabel, Modifier.weight(1f), style = PosterType.label, textAlign = TextAlign.End)
                    }
                }
            }
        },
        floorGap = 8.dp,
        actionsBottom = 10.dp,
        sheetFills = true,
        sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp),
        sheet = {
            SegmentedTabs(listOf("How", "Mistakes", "Easier"), tab, { tab = it })
            when (tab) {
                0 -> How(ui, onVideo, onOffer)
                1 -> Mistakes(ui)
                else -> Easier(ui, onUse)
            }
        },
        bottomBar = if (action == null && onCheckForm == null) null else {
            {
                Column(Modifier.fillMaxWidth().background(c.sheet).navigationBarsPadding().padding(20.dp, 8.dp, 20.dp, 12.dp)) {
                    when {
                        onCheckForm == null -> action?.invoke()
                        action == null -> CheckFormButton(onCheckForm, Modifier.fillMaxWidth())
                        else -> PosterActions(
                            { Box(it, propagateMinConstraints = true) { action() } },
                            { CheckFormButton(onCheckForm, it) },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun CheckFormButton(onClick: () -> Unit, modifier: Modifier) {
    PillButton("Check my form", onClick, modifier, PillStyle.Soft, icon = PosterIcons.Camera, fontSize = 17.sp, padding = 16.dp)
}

/** The cues beside the figure that the slider moves, each at its body part where the pose allows it. */
@Composable
private fun Stage(ui: GuideUi, motion: Motion, t: () -> Float) {
    val description = "Side view of the ${ui.name.lowercase()}"
    val squat = ui.exerciseId == "goblet_squat"
    val box = remember(motion) { if (squat) boxAround(motion, listOf(motion.pose(0f), motion.pose(1f))) else motion.viewBox }
    val figure: @Composable (Modifier) -> Unit = { modifier ->
        if (motion.loops) {
            FigureView(motion, description, modifier)
        } else if (squat) {
            val now = t()
            PoseView(
                motion, motion.pose(now), box, description, modifier,
                hipLine = HipLineColor.copy(alpha = .8f).takeIf { now > .9f && !PosterTheme.colors.dark },
            )
        } else {
            FigureView(motion, description, t, modifier)
        }
    }
    // A figure that goes round, or a lying one, has no body part that a line could point at.
    val pointed = remember(motion) {
        !motion.loops && figureBounds(listOf(motion.pose(1f)), motion.props).let { it.height > it.width }
    }
    if (pointed) {
        Callouts(ui.cues, motion, box, t, figure)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(.45f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ui.cues.forEach { Text(it, style = PosterType.strong) }
            }
            figure(Modifier.weight(.55f).height(240.dp))
        }
    }
}

/** Which of the pictured mistakes to show, when there is more than one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choose(motion: Motion, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        motion.mistakes.forEachIndexed { i, m ->
            PillButton(
                m.label, { onSelect(i) },
                style = if (i == selected) PillStyle.Primary else PillStyle.Soft, height = 48.dp, fontSize = 16.sp,
            )
        }
    }
}

@Composable
private fun Step(title: String, detail: String? = null) {
    Column {
        Text(title, style = if (detail == null) PosterType.row else PosterType.strong)
        if (detail != null) Text(detail, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
    }
}

@Composable
private fun ColumnScope.How(ui: GuideUi, onVideo: () -> Unit, onOffer: (String) -> Unit) {
    val g = ui.guide
    ui.offerFirst?.let { id ->
        val first = Exercises.byId[id]?.name?.lowercase() ?: return@let
        SheetCard(color = PosterTheme.colors.accent, contentColor = PosterTheme.colors.onAccent) {
            Text("Learn the $first first", style = PosterType.strong)
            Text("It teaches the same hip move and is easier to get right. You choose.", style = PosterType.detail)
            PillButton("Show the $first", { onOffer(id) }, Modifier.padding(top = 8.dp), height = 56.dp, fontSize = 17.sp)
        }
    }
    Feels.byId[ui.exerciseId]?.let { feel ->
        SheetCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                FeelLines(feel, Modifier.weight(1f))
                BodyMapView(feel, 150.dp)
            }
            if (g != null) {
                Text(g.stop, Modifier.padding(top = 10.dp), color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
            }
        }
    }
    ui.firstDay?.let { Text(it, style = PosterType.strong) }
    if (g == null) {
        ui.cues.forEach { Step(it) }
    } else {
        SheetHeading("Set up")
        g.setup.forEachIndexed { i, text -> Numbered(i + 1, text, PosterType.row) }
        SheetHeading("The move")
        g.steps.forEachIndexed { i, text -> Numbered(i + 1, text, PosterType.strong) }
        SheetCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Step("Breathe", g.breathe)
                g.tempo?.let {
                    val still = if (it.pauseSec > 0) ", ${it.pauseSec} still" else ""
                    Step("Pace", "${it.downSec} seconds down$still, ${it.upSec} up.")
                }
            }
        }
    }
    PillButton("Watch a video", onVideo, Modifier.fillMaxWidth(), style = PillStyle.Mist, icon = PosterIcons.Video, height = 56.dp)
    g?.source?.let { url ->
        val uri = LocalUriHandler.current
        PillButton(
            "Where this comes from", { runCatching { uri.openUri(url) } }, Modifier.fillMaxWidth(),
            style = PillStyle.Mist, height = 56.dp,
        )
    }
}

/** One numbered step: the number gives the order at a glance. */
@Composable
private fun Numbered(number: Int, text: String, style: TextStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(28.dp).background(PosterTheme.colors.mist, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", style = PosterType.label)
        }
        Text(text, Modifier.weight(1f).padding(top = 3.dp), style = style)
    }
}

@Composable
private fun Mistakes(ui: GuideUi) {
    val g = ui.guide ?: return Text("No notes for this one yet.", style = PosterType.row)
    g.mistakes.forEach { Step(it.see, it.fix) }
    Step("Stop", g.stop)
}

@Composable
private fun Easier(ui: GuideUi, onUse: (String) -> Unit) {
    val g = ui.guide
    if (g != null) {
        Version("Easier", g.easier, ui.canUse, onUse)
        Version("Harder", g.harder, ui.canUse, onUse)
        ui.firstDay?.let { Step("Weight", it) }
        Step("Stop if something hurts", g.stop)
    }
    ui.safety.forEach { Text(it, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail) }
}

/** [text] is an exercise id or a short sentence. */
@Composable
private fun Version(title: String, text: String, canUse: Set<String>, onUse: (String) -> Unit) {
    val other = Exercises.byId[text]
    Step(title, other?.name ?: text)
    if (other != null && other.id in canUse) {
        PillButton("Do ${other.name.lowercase()} today", { onUse(other.id) }, Modifier.fillMaxWidth(), PillStyle.Mist, height = 56.dp)
    }
}

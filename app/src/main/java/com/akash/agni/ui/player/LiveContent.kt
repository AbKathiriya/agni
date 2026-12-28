package com.akash.agni.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.figure.ExercisePoses
import com.akash.agni.ui.poster.BigNumber
import com.akash.agni.ui.poster.BigTimer
import com.akash.agni.ui.poster.FeelRow
import com.akash.agni.ui.poster.FloorTextButton
import com.akash.agni.ui.poster.HeroFigure
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterActions
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterScaffold
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.ProgressSegments
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.Stepper
import com.akash.agni.ui.poster.figureBounds

/** What the buttons of the set view do. */
class LiveActions(
    val close: () -> Unit = {},
    val voice: () -> Unit = {},
    val menu: () -> Unit = {},
    val how: () -> Unit = {},
    val busy: () -> Unit = {},
    val hurt: () -> Unit = {},
    val reps: (Int) -> Unit = {},
    val weight: (Int) -> Unit = {},
    val done: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** The set you are doing, with numbers that you can read from the floor. */
@Composable
fun LiveContent(ui: LiveUi, voiceOn: Boolean, actions: LiveActions) {
    val c = PosterTheme.colors
    // With large text only the main button stays pinned, or there would be no room left to scroll in.
    val large = LocalDensity.current.fontScale > 1.15f
    val motion = remember(ui.exerciseId) { ExercisePoses.motion(ui.exerciseId) }
    val pose = remember(motion) { motion?.pose?.invoke(if (motion.loops) .25f else 1f) }
    // A lying or sitting figure is wide: it gets room of its own under the numbers.
    val wide = remember(motion) {
        motion != null && pose != null && figureBounds(listOf(pose), motion.props).let { it.width > it.height * 1.1f }
    }
    val hero = if (motion != null && pose != null) {
        HeroFigure(
            pose, "The ${ui.name.lowercase()}", PosterTheme.figureColors, motion.props,
            originX = if (wide) .5f else .73f, dpPerUnit = if (ui.mode == LiveMode.HOLD) 4.4f else 3f,
        )
    } else null

    PosterScaffold(
        topBar = { PlayerTopBar(ui.heartRate, voiceOn, actions.close, actions.voice, actions.menu) },
        title = {
            Column {
                ProgressSegments(ui.move, ui.moves, Modifier.padding(top = 4.dp, bottom = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        PosterTitle(ui.name, size = 40.sp, maxLines = 2, lineHeight = .95f)
                        Text(ui.subtitle, style = PosterType.body)
                    }
                    PillButton("How?", actions.how, style = PillStyle.Soft, height = 56.dp, fontSize = 17.sp, padding = 16.dp)
                }
            }
        },
        text = {
            Column {
                when (ui.mode) {
                    LiveMode.REPS -> {
                        Column(
                            Modifier.semantics(mergeDescendants = true) {
                                contentDescription = "Aim for ${ui.target} reps" + if (ui.perSide) " on each side" else ""
                            },
                        ) {
                            BigNumber("${ui.target}", Modifier.fillMaxWidth(.5f), size = 140.sp, lineHeight = .8f)
                            Text(
                                if (ui.perSide) "reps each side" else "reps to aim for",
                                Modifier.padding(top = 8.dp), style = PosterType.text(20.sp, 600, 1.15f),
                            )
                        }
                    }
                    LiveMode.HOLD -> {
                        Text(ui.phaseWord.orEmpty(), style = PosterType.text(28.sp, 700, 1.15f))
                        BigTimer(ui.secondsLeft, Modifier.fillMaxWidth(if (wide) 1f else .55f), size = if (wide) 190.sp else 130.sp)
                    }
                    LiveMode.INTERVALS -> {
                        PosterTitle(if (ui.hard) "Hard" else "Easy", Modifier.fillMaxWidth(.55f), size = 72.sp, maxLines = 1)
                        BigTimer(ui.partSecondsLeft, Modifier.fillMaxWidth(.55f), size = 120.sp)
                        Text(minutesLeft(ui.secondsLeft) + " in all", style = PosterType.body)
                    }
                    LiveMode.CARDIO -> {
                        BigTimer(ui.secondsLeft, Modifier.fillMaxWidth(.58f), size = 108.sp)
                        Text("left", style = PosterType.text(20.sp, 600, 1.15f))
                        ui.heartRate?.let {
                            BigNumber("$it", Modifier.padding(top = 12.dp).fillMaxWidth(.4f), size = 80.sp)
                            Text("heart rate", style = PosterType.text(18.sp, 600, 1.15f))
                        }
                    }
                }
                if (ui.paused) Text("Paused", Modifier.padding(top = 8.dp), style = PosterType.heading)
                val words = listOfNotNull(ui.painNote, ui.cue).joinToString(" ")
                if (words.isNotEmpty()) {
                    Text(
                        words,
                        Modifier.padding(top = 20.dp).fillMaxWidth(if (wide) 1f else .46f),
                        style = PosterType.text(20.sp, 700, 1.2f),
                    )
                }
            }
        },
        hero = hero,
        actions = {
            ui.feel?.let {
                SheetCard(Modifier.fillMaxWidth(), color = c.sheet, contentColor = c.onSheet, radius = 16.dp, onClick = actions.how) {
                    FeelRow(it)
                    if (ui.mode == LiveMode.REPS) ui.coach?.let { why ->
                        Text(why, Modifier.padding(top = 8.dp), color = c.onSheetVariant, style = PosterType.label)
                    }
                }
            }
            if (ui.mode == LiveMode.REPS) {
                Stepper(
                    "${ui.reps}", "reps done", { actions.reps(-1) }, { actions.reps(1) }, "Fewer reps", "More reps",
                )
                ui.weight?.let {
                    Stepper(it, ui.weightLabel, { actions.weight(-1) }, { actions.weight(1) }, "Less weight", "More weight")
                }
            }
            if (large) OtherButtons(ui, actions)
        },
        floorGap = 14.dp,
        heroRoom = if (!wide) 0.dp else if (ui.mode == LiveMode.HOLD) 165.dp else 130.dp,
        actionsBottom = 12.dp,
        // The main button is pinned, so that large text or a small phone never pushes it off the screen.
        bottomBar = {
            CompositionLocalProvider(LocalContentColor provides c.field.onFloor) {
                Column(
                    Modifier.fillMaxWidth().background(c.field.floor).navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MainButtons(ui, actions)
                    if (!large) OtherButtons(ui, actions)
                }
            }
        },
    )
}

@Composable
private fun MainButtons(ui: LiveUi, actions: LiveActions) {
    if (ui.mode == LiveMode.REPS) {
        PillButton(
            "Set done", actions.done, Modifier.fillMaxWidth(), icon = PosterIcons.Check, height = 76.dp,
            fontSize = 24.sp,
        )
    } else {
        PosterActions(
            {
                if (ui.paused) {
                    PillButton("Resume", actions.pause, it, icon = PosterIcons.Play, height = 76.dp, fontSize = 24.sp)
                } else {
                    PillButton("Done", actions.done, it, icon = PosterIcons.Check, height = 76.dp, fontSize = 24.sp)
                }
            },
            {
                if (ui.paused) PillButton("Done", actions.done, it, PillStyle.Soft, height = 76.dp)
                else PillButton("Pause", actions.pause, it, PillStyle.Soft, icon = PosterIcons.Pause, height = 76.dp)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherButtons(ui: LiveUi, actions: LiveActions) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (ui.canSwap) FloorTextButton("Machine is busy", actions.busy, Modifier.heightIn(min = 56.dp))
        FloorTextButton("Something hurts", actions.hurt, Modifier.heightIn(min = 56.dp))
    }
}

private fun minutesLeft(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

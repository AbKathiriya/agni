package com.akash.agni.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.ui.poster.BigTimer
import com.akash.agni.ui.poster.EffortTiles
import com.akash.agni.ui.poster.FeelRow
import com.akash.agni.ui.poster.InfoLine
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RestBar
import com.akash.agni.ui.poster.SheetCard

class RestActions(
    val close: () -> Unit = {},
    val voice: () -> Unit = {},
    val menu: () -> Unit = {},
    val rate: (Int) -> Unit = {},
    val lighter: () -> Unit = {},
    val how: () -> Unit = {},
    val busy: () -> Unit = {},
    val hurt: () -> Unit = {},
    val addTime: () -> Unit = {},
    val start: () -> Unit = {},
    val pause: () -> Unit = {},
)

/** The rest, on a dark screen so that you see at once that it is one. Show it inside a dark [PosterTheme]. */
@Composable
fun RestContent(ui: RestUi, canSwap: Boolean, voiceOn: Boolean, actions: RestActions) {
    val c = PosterTheme.colors
    CompositionLocalProvider(LocalContentColor provides c.onSheet) {
        Column(Modifier.fillMaxSize().background(c.sheet).statusBarsPadding()) {
            PlayerTopBar(ui.heartRate, voiceOn, actions.close, actions.voice, actions.menu)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(if (ui.paused) "Rest, paused" else "Rest", color = c.onSheetVariant, style = PosterType.text(22.sp, 700, 1.2f))
                        BigTimer(ui.secondsLeft, Modifier.fillMaxWidth(), size = 190.sp)
                        RestBar(ui.secondsLeft, ui.totalSeconds)
                    }
                    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (ui.ask) {
                            PosterTitle("How many more\ncould you do?", size = 38.sp, lineHeight = .98f)
                            EffortTiles(ui.rir, actions.rate)
                        }
                        ui.conclusion?.let { conclusion ->
                            Text(conclusion.text, style = PosterType.strong)
                            conclusion.lighter?.let {
                                PillButton(it, actions.lighter, Modifier.fillMaxWidth(), PillStyle.Accent, height = 56.dp)
                            }
                        }
                        SheetCard(Modifier.fillMaxWidth(), radius = 24.dp) {
                            InfoLine(ui.nextTitle, ui.nextDetail) {
                                Box(
                                    Modifier.size(60.dp).background(PosterColors.Genda, RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center,
                                ) { ExerciseGlyph(ui.nextExerciseId, PosterColors.Ink, Modifier.size(46.dp)) }
                            }
                            ui.nextFeel?.let { FeelRow(it, Modifier.padding(top = 12.dp)) }
                            ui.painNote?.let { Text(it, Modifier.padding(top = 8.dp), style = PosterType.strong) }
                        }
                    }
                }
            }
            // Pinned, so that they are never below the fold.
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("How?", actions.how, Modifier.weight(1f), PillStyle.Mist, height = 56.dp, fontSize = 16.sp, padding = 8.dp)
                if (canSwap) {
                    PillButton("Busy", actions.busy, Modifier.weight(1f), PillStyle.Mist, height = 56.dp, fontSize = 16.sp, padding = 8.dp)
                }
                PillButton("It hurts", actions.hurt, Modifier.weight(1f), PillStyle.Mist, height = 56.dp, fontSize = 16.sp, padding = 8.dp)
            }
            Row(
                Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PillButton("+15 s", actions.addTime, style = PillStyle.Mist, height = 64.dp)
                if (ui.paused) {
                    PillButton("Resume", actions.pause, Modifier.weight(1f), icon = PosterIcons.Play, height = 64.dp)
                } else {
                    PillButton(ui.startLabel, actions.start, Modifier.weight(1f), icon = PosterIcons.Play, height = 64.dp)
                }
            }
        }
    }
}

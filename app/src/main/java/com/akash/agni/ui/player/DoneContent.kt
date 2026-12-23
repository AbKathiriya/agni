package com.akash.agni.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.ui.poster.ConfettiBurst
import com.akash.agni.ui.poster.DayState
import com.akash.agni.ui.poster.HeroFigure
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterBody
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterPoses
import com.akash.agni.ui.poster.PosterScaffold
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterTopBar
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.Stat
import com.akash.agni.ui.poster.StatRow
import com.akash.agni.ui.poster.WeekDay
import com.akash.agni.ui.poster.WeekStrip

private fun DayMark.weekDay() = WeekDay(
    label, name, kind,
    when (mark) {
        Mark.DONE -> DayState.DONE
        Mark.MISSED -> DayState.MISSED
        Mark.QUIET -> DayState.UPCOMING
    },
)

/** The finished workout. */
@Composable
fun DoneContent(ui: DoneUi, onClose: () -> Unit) {
    PosterScaffold(
        topBar = { PosterTopBar { RoundIconButton(PosterIcons.Close, "Close", onClose, size = 56.dp) } },
        title = { PosterTitle(ui.title, size = 118.sp, lineHeight = .82f) },
        titleTop = (-20).dp,
        text = {
            ui.text?.let { PosterBody(it, Modifier.padding(top = 22.dp), .48f, weight = 650, size = 20.sp) }
        },
        hero = HeroFigure(
            if (ui.completed) PosterPoses.cheer else PosterPoses.stand,
            if (ui.completed) "A man with both arms up" else "A man standing",
            PosterTheme.figureColors, originX = .76f, dpPerUnit = 2.55f,
        ),
        sheetFills = true,
        fieldHeight = 480.dp,
        sheetPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
        sheetArrangement = Arrangement.spacedBy(18.dp),
        sheet = {
            StatRow(ui.stats.map { Stat(it.first, it.second) })
            WeekStrip(ui.week.map { it.weekDay() })
            Spacer(Modifier.weight(1f))
            PillButton(ui.button, onClose, Modifier.fillMaxWidth())
        },
        overlay = { if (ui.completed) ConfettiBurst() },
    )
}

/** A short message with one or two buttons: saving, not saved, nothing done, another workout is open. */
@Composable
fun MessageContent(
    title: String,
    text: String,
    button: String?,
    onButton: () -> Unit,
    second: String? = null,
    onSecond: () -> Unit = {},
) {
    PosterScaffold(
        title = { PosterTitle(title, Modifier.padding(top = 56.dp), size = 72.sp, maxLines = 3, lineHeight = .9f) },
        text = { PosterBody(text, widthFraction = 1f) },
        sheetFills = true,
        sheet = {
            Spacer(Modifier.weight(1f))
            if (button != null) PillButton(button, onButton, Modifier.fillMaxWidth())
            if (second != null) PillButton(second, onSecond, Modifier.fillMaxWidth(), com.akash.agni.ui.poster.PillStyle.Mist)
        },
    )
}

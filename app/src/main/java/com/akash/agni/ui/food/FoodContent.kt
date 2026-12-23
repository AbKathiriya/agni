package com.akash.agni.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.domain.food.overLine
import com.akash.agni.ui.components.commas
import com.akash.agni.ui.poster.MeterBar
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetHeading
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val LONG_DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

internal fun FoodState.shortDay() = day.format(DAY)

/** Past days have their own color, so a log never lands on the wrong day unnoticed. */
private val PastLight = Color(0xFFFFB61E)
private val PastDark = Color(0xFF4A3300)

/**
 * The Food screen. [keyboardUp] shrinks the header so that the field and the confirm list stay in view.
 * [panel] is the screen open on top, held by the caller so that tests can show each one.
 */
@Composable
fun FoodContent(
    state: FoodState,
    text: String,
    actions: FoodActions,
    modifier: Modifier = Modifier,
    keyboardUp: Boolean = false,
    panel: FoodPanel? = null,
    onPanel: (FoodPanel?) -> Unit = {},
    onSpeak: () -> Unit = {},
    notice: String? = null,
    bottomBar: @Composable () -> Unit = {},
) {
    val c = PosterTheme.colors
    val field = when {
        state.isToday -> c.field.field
        c.dark -> PastDark
        else -> PastLight
    }
    val focus = remember { FocusRequester() }
    Box(modifier.fillMaxSize()) {
        // Hidden from a screen reader while a panel covers it.
        val covered = if (panel == null) Modifier else Modifier.clearAndSetSemantics { }
        Column(Modifier.fillMaxSize().background(c.sheet).imePadding().then(covered)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                CompositionLocalProvider(LocalContentColor provides c.field.on) {
                    Column(Modifier.fillMaxWidth().background(field).statusBarsPadding()) {
                        if (keyboardUp) CompactHeader(state) else Header(state, actions)
                    }
                }
                Box(Modifier.fillMaxWidth().background(field)) {
                    Column(
                        Modifier.fillMaxWidth()
                            .background(c.sheet, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .then(if (keyboardUp) Modifier else Modifier.padding(top = 4.dp))
                            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides c.onSheet) {
                            Entry(state, text, actions, focus, onPanel, onSpeak, notice, addPinned = keyboardUp)
                            if (text.isBlank()) {
                                Usual(state, actions, onPanel)
                                Treat(state)
                                DayList(state, actions, onPanel) { meal -> actions.addTo(meal); focus.requestFocus() }
                            }
                        }
                    }
                }
            }
            if (keyboardUp) AddButton(state, actions, Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            state.undo?.let { UndoRow(it, actions) }
            if (!keyboardUp) bottomBar()
        }
        panel?.let { FoodPanelView(it, state, actions, onPanel) }
    }
}

@Composable
private fun Header(state: FoodState, actions: FoodActions) {
    val c = PosterTheme.colors
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Rounded.ChevronLeft, "Previous day", { actions.shiftDay(-1) })
            Text(
                if (state.isToday) "Today, ${state.shortDay()}" else state.day.format(LONG_DAY),
                Modifier.weight(1f).semantics { heading() },
                style = PosterType.text(17.sp, if (state.isToday) 600 else 700, 1.2f),
                textAlign = TextAlign.Center,
            )
            RoundIconButton(
                Icons.Rounded.ChevronRight, "Next day", { actions.shiftDay(1) },
                // The place stays, so the day does not jump sideways.
                tint = if (state.isToday) Color.Transparent else LocalContentColor.current,
            )
        }
        if (!state.isToday) {
            Text(
                "Not today. What you add goes to ${state.shortDay()}.",
                Modifier.fillMaxWidth(), style = PosterType.label, textAlign = TextAlign.Center,
            )
            PillButton(
                "Back to today", actions::backToToday,
                Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                height = 44.dp, fontSize = 17.sp,
            )
        }
        val target = state.target
        val eaten = state.eaten.roundToInt()
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (target != null) {
                    val left = target - eaten
                    PosterTitle(kotlin.math.abs(left).commas(), size = 104.sp, maxLines = 1)
                    Text("kcal ${if (left >= 0) "left of" else "over"} ${target.commas()}", style = PosterType.body)
                } else {
                    PosterTitle(eaten.commas(), size = 104.sp, maxLines = 1)
                    Text("kcal eaten", style = PosterType.body)
                }
            }
            Column(Modifier.weight(.8f).padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                Text("${state.protein.roundToInt()} g", style = PosterType.poster(46.sp, .95f))
                Text(
                    state.proteinGoal?.let { "protein, goal $it" } ?: "protein",
                    style = PosterType.detail, textAlign = TextAlign.End,
                )
            }
        }
        if (target != null && target > 0) {
            MeterBar(
                eaten.toFloat() / target, "${eaten.commas()} of ${target.commas()} kcal eaten",
                Modifier.padding(top = 12.dp), fill = c.field.on, track = Color.White.copy(alpha = if (c.dark) .2f else .5f),
            )
            if (eaten > target) {
                Text(overLine(eaten - target, state.bank, state.isToday), Modifier.padding(top = 8.dp), style = PosterType.body)
            }
        }
    }
}

/** With the keyboard up: one line with the same numbers. */
@Composable
private fun CompactHeader(state: FoodState) {
    val eaten = state.eaten.roundToInt()
    val kcal = state.target?.let { if (it >= eaten) "${(it - eaten).commas()} kcal left" else "${(eaten - it).commas()} kcal over" }
        ?: "${eaten.commas()} kcal eaten"
    Text(
        listOfNotNull(state.shortDay().takeIf { !state.isToday }, kcal, "${state.protein.roundToInt()} g protein").joinToString(" · "),
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        style = PosterType.body,
    )
}

@Composable
private fun Treat(state: FoodState) {
    val bank = state.bank ?: return
    if (state.treatKcal <= 0 || state.treatName.isBlank()) return
    val c = PosterTheme.colors
    val toGo = state.treatKcal - bank
    val line = if (toGo <= 0) "${state.treatName} fits this week" else "${state.treatName}: ${toGo.commas()} kcal to go"
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFFFB61E), RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = Color(0xFF1C1646)
        Text(line, Modifier.weight(1f), color = ink, style = PosterType.text(17.sp, 600, 1.25f))
        MeterBar(
            bank.toFloat() / state.treatKcal, "${maxOf(bank, 0).commas()} of ${state.treatKcal.commas()} kcal saved",
            Modifier.padding(start = 14.dp).weight(.4f), height = 10.dp, fill = ink, track = ink.copy(alpha = .2f),
        )
    }
}

@Composable
private fun UndoRow(bar: UndoBar, actions: FoodActions) {
    val c = PosterTheme.colors
    LaunchedEffect(bar.id) {
        delay(8_000)
        actions.dismissUndo()
    }
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(c.action, RoundedCornerShape(20.dp))
            .heightIn(min = 56.dp)
            .padding(start = 18.dp, end = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(bar.message, Modifier.weight(1f).padding(vertical = 10.dp), color = c.onAction, style = PosterType.row)
        if (bar.canUndo) {
            TextButton(onClick = actions::undo) {
                Text("Undo", color = if (c.dark) c.onAction else Color(0xFFFFB61E), style = PosterType.button)
            }
        }
    }
}

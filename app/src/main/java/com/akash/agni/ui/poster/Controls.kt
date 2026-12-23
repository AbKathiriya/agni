package com.akash.agni.ui.poster

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * A number with minus and plus. Hold a button to step again and again.
 *
 * `Stepper("12", "reps done", onMinus = vm::fewer, onPlus = vm::more, minusLabel = "Fewer reps", plusLabel = "More reps")`
 */
@Composable
fun Stepper(
    value: String,
    label: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    val c = PosterTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(if (c.dark) c.mist else c.sheet)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton(PosterIcons.Minus, minusLabel, onMinus, minusEnabled)
        Column(
            // Read out after a change, so that you hear what a press did.
            Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PosterNumber(value, 36.sp, color = c.onSheet)
            Text(label, color = c.onSheet, style = PosterType.label, textAlign = TextAlign.Center)
        }
        StepButton(PosterIcons.Plus, plusLabel, onPlus, plusEnabled)
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onStep: () -> Unit, enabled: Boolean) {
    val c = PosterTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    val haptics = rememberHaptics()
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, enabled) {
        if (!pressed || !enabled) return@LaunchedEffect
        repeated = false
        delay(450)
        while (true) {
            repeated = true
            haptics.tick()
            step()
            delay(90)
        }
    }
    Box(
        Modifier
            .size(56.dp)
            .alpha(if (enabled) 1f else .35f)
            .clip(CircleShape)
            .background(if (c.dark) c.sheet else c.mist)
            .clickable(source, ripple(), enabled = enabled, role = Role.Button) {
                // The release after a long press must not add one more step.
                if (!repeated) {
                    haptics.tick()
                    step()
                }
                repeated = false
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(28.dp), tint = c.onSheet)
    }
}

/** One choice of [ChoiceTiles]: a short [title] ("20", "Tired") and a line under it. */
@Immutable
data class Choice<T>(val value: T, val title: String, val detail: String)

/**
 * A row of large tiles, one of them picked. Numbers are drawn large.
 *
 * `ChoiceTiles(listOf(Choice(20, "20", "minutes"), Choice(45, "45", "minutes")), minutes, vm::setMinutes)`
 */
@Composable
fun <T> ChoiceTiles(choices: List<Choice<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = PosterTheme.colors
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (choice in choices) {
            val on = choice.value == selected
            val content = if (on) c.onSelected else c.onSheet
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 76.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) c.selected else c.mist)
                    .selectable(on, role = Role.RadioButton) {
                        haptics.tick()
                        onSelect(choice.value)
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val number = choice.title.all { it.isDigit() }
                if (number) {
                    PosterNumber(choice.title, 38.sp, lineHeight = .9f, color = content)
                } else {
                    Text(choice.title, color = content, style = PosterType.text(20.sp, 700, 1.15f), textAlign = TextAlign.Center)
                }
                Text(choice.detail, color = content, style = PosterType.text(14.sp, 500, 1.15f), textAlign = TextAlign.Center)
            }
        }
    }
}

/**
 * "How many more could you do?": 0, 1, 2, 3 and 4 or more.
 *
 * `EffortTiles(selected = reserve, onSelect = vm::setReserve)`
 */
@Composable
fun EffortTiles(selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = PosterTheme.colors
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (n in 0..4) {
            val on = n == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) c.selected else c.mist)
                    .selectable(on, role = Role.RadioButton) {
                        haptics.tick()
                        onSelect(n)
                    }
                    .semantics { contentDescription = if (n == 4) "4 or more" else "$n more" },
                contentAlignment = Alignment.Center,
            ) {
                PosterNumber(
                    if (n == 4) "4+" else "$n",
                    30.sp,
                    Modifier.clearAndSetSemantics {},
                    color = if (on) c.onSelected else c.onSheet,
                )
            }
        }
    }
}

/**
 * Two or three tabs in one rounded track.
 *
 * `SegmentedTabs(listOf("How", "Mistakes", "Easier"), tab, onSelect = { tab = it })`
 */
@Composable
fun SegmentedTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = PosterTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .clip(RoundedCornerShape(26.dp))
            .background(c.mist)
            .padding(2.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        titles.forEachIndexed { i, title ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (on) c.selected else androidx.compose.ui.graphics.Color.Transparent)
                    .selectable(on, role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    color = if (on) c.onSelected else c.onSheet,
                    style = PosterType.text(17.sp, 700, 1.1f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * A slider with a thin track and a round knob, to scrub a move from start to end.
 *
 * `PosterSlider(t, { t = it }, "Move through the rep", Modifier.weight(1f))`
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosterSlider(value: Float, onValueChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.semantics { contentDescription = label },
        thumb = { Box(Modifier.size(18.dp).clip(CircleShape).background(color)) },
        track = { state ->
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(color.copy(alpha = .25f))) {
                Box(Modifier.fillMaxWidth(state.value.coerceIn(0f, 1f)).fillMaxHeight().background(color))
            }
        },
    )
}

/**
 * The main button and the one beside it. When both do not fit on one line (large fonts, small phones), they
 * stack at full width. Do not give them a weight.
 *
 * `PosterActions({ StartButton("Start, 45 min", onStart, it) }, { PillButton("Adjust", onAdjust, it, PillStyle.Soft) })`
 */
@Composable
fun PosterActions(
    primary: @Composable (Modifier) -> Unit,
    secondary: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf({ primary(Modifier) }, { secondary(Modifier) }),
        modifier = modifier.fillMaxWidth(),
    ) { (first, second), constraints ->
        val width = constraints.maxWidth
        val gap = 10.dp.roundToPx()
        val a = first.first()
        val b = second.first()
        val side = b.maxIntrinsicWidth(Constraints.Infinity)
        if (a.maxIntrinsicWidth(Constraints.Infinity) + gap + side <= width) {
            val rest = width - gap - side
            val height = maxOf(a.maxIntrinsicHeight(rest), b.maxIntrinsicHeight(side))
            val left = a.measure(Constraints.fixed(rest, height))
            val right = b.measure(Constraints.fixed(side, height))
            layout(width, height) {
                left.place(0, 0)
                right.place(rest + gap, 0)
            }
        } else {
            val full = Constraints(minWidth = width, maxWidth = width)
            val top = a.measure(full)
            val bottom = b.measure(full)
            layout(width, top.height + gap + bottom.height) {
                top.place(0, 0)
                bottom.place(0, top.height + gap)
            }
        }
    }
}

package com.akash.agni.ui.food

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akash.agni.data.Meal
import com.akash.agni.domain.food.amountText
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton

/**
 * A full screen over the Food screen, for everything that has fields. It is part of the screen (not a
 * dialog window), so it moves above the keyboard and the footer buttons stay in view.
 */
@Composable
internal fun Panel(
    title: String,
    onClose: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onClose)
    val c = PosterTheme.colors
    Column(
        Modifier.fillMaxSize().background(c.sheet)
            // Takes the touches, so nothing under the panel is pressed by accident.
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = PosterType.text(PosterType.day.fontSize, 700, 1.2f))
            RoundIconButton(PosterIcons.Close, "Close", onClose)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (footer != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = footer)
        }
    }
}

/** One choice in a row of pills. */
@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, role: Role = Role.RadioButton) {
    val c = PosterTheme.colors
    Text(
        text,
        modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (selected) c.selected else c.mist)
            .selectable(selected, role = role, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        color = if (selected) c.onSelected else c.onSheet,
        style = PosterType.text(PosterType.detail.fontSize, 600, 1.25f),
        textAlign = TextAlign.Center,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
internal fun MealChips(selected: Meal, onSelect: (Meal) -> Unit) {
    Chips { Meal.entries.forEach { m -> Chip(m.label, m == selected, { onSelect(m) }) } }
}

/** Minus, the amount in home units, plus. */
@Composable
internal fun AmountStepper(
    servings: Double,
    unit: String,
    name: String,
    onLess: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = PosterTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(PosterIcons.Minus, "Less $name", onLess, size = 44.dp, container = c.mist)
        Text(
            amountText(servings, unit),
            Modifier.widthIn(min = 92.dp).padding(horizontal = 8.dp),
            style = PosterType.strong,
            textAlign = TextAlign.Center,
        )
        RoundIconButton(PosterIcons.Plus, "More $name", onMore, size = 44.dp, container = c.mist)
    }
}

@Composable
internal fun TextInput(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value, onChange, modifier, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

@Composable
internal fun NumberInput(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value, { next -> onChange(next.filter { it.isDigit() || it == '.' || it == ',' }) }, modifier,
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** A typed number; a comma counts as the decimal point. Null when it is not a number yet. */
internal fun String.number(): Double? = replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && !it.isInfinite() }

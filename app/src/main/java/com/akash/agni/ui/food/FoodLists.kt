package com.akash.agni.ui.food

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akash.agni.data.Food
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.domain.food.DraftLine
import com.akash.agni.domain.food.Fix
import com.akash.agni.domain.food.amountText
import com.akash.agni.domain.food.stepServings
import com.akash.agni.ui.poster.commas
import com.akash.agni.ui.poster.kcal
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SheetHeading
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** "What did you eat?": the field, and below it either the confirm list or the search results. */
@Composable
internal fun Entry(
    state: FoodState,
    text: String,
    actions: FoodActions,
    focus: FocusRequester,
    onPanel: (FoodPanel?) -> Unit,
    onSpeak: () -> Unit,
    notice: String?,
    addPinned: Boolean = false,
) {
    val c = PosterTheme.colors
    val keyboard = LocalFocusManager.current
    SheetHeading("What did you eat?")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).background(c.mist, RoundedCornerShape(30.dp)).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = PosterType.text(20.sp, 550, 1.2f).copy(color = c.onSheet)
        BasicTextField(
            text,
            actions::setText,
            Modifier.weight(1f).focusRequester(focus).padding(vertical = 14.dp).semantics { contentDescription = "What did you eat?" },
            textStyle = style,
            cursorBrush = SolidColor(c.onSheet),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboard.clearFocus() }),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("3 rotli, dal, chai", style = style.copy(color = c.onSheetVariant))
                    inner()
                }
            },
        )
        if (text.isNotEmpty()) RoundIconButton(PosterIcons.Close, "Clear", { actions.setText("") })
        RoundIconButton(PosterIcons.Mic, "Say it", onSpeak, container = c.sheet)
    }
    notice?.let { Text(it, style = PosterType.detail) }
    state.addingTo?.let { meal ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Adding to ${meal.label.lowercase()}", Modifier.weight(1f), style = PosterType.label)
            TextButton(onClick = { actions.addTo(null) }) { Text("Any meal") }
        }
    }
    if (state.draft.isNotEmpty()) ConfirmList(state, actions, onPanel, addPinned)
    state.matches?.let { Matches(it, state, onPanel) }
}

@Composable
private fun ConfirmList(state: FoodState, actions: FoodActions, onPanel: (FoodPanel?) -> Unit, addPinned: Boolean) {
    state.draft.forEach { line ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (line.food == null) Unknown(line, actions, onPanel) else Known(line, state, actions, onPanel)
            HorizontalDivider(color = PosterTheme.colors.line)
        }
    }
    val ready = state.draft.filter { it.food != null }
    if (ready.isEmpty()) return
    val byId = state.foods.associateBy { it.id }
    val total = ready.sumOf { (byId[it.food?.id]?.kcal ?: 0.0) * it.servings }
    MealChips(state.draftMeal, actions::setDraftMeal)
    Text("${total.kcal()} kcal together", style = PosterType.strong)
    if (!addPinned) AddButton(state, actions)
}

/** "Add 3 foods". With the keyboard up it sits right above it, so a long list never hides it. */
@Composable
internal fun AddButton(state: FoodState, actions: FoodActions, modifier: Modifier = Modifier) {
    val ready = state.draft.count { it.food != null }
    if (ready == 0) return
    val what = if (ready == 1) "Add 1 food" else "Add $ready foods"
    PillButton(
        if (state.isToday) what else "$what to ${state.shortDay()}",
        actions::addDraft,
        modifier.fillMaxWidth(),
        height = 56.dp,
    )
}

@Composable
private fun Known(line: DraftLine, state: FoodState, actions: FoodActions, onPanel: (FoodPanel?) -> Unit) {
    val food = line.food ?: return
    val row = state.foods.firstOrNull { it.id == food.id } ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(food.name, Modifier.weight(1f), style = PosterType.strong)
        Text("${(row.kcal * line.servings).kcal()} kcal", style = PosterType.detail, color = PosterTheme.colors.onSheetVariant)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AmountStepper(
            line.servings, food.unit, food.name,
            onLess = { actions.fix(line.key, Fix(servings = stepServings(line.servings, up = false))) },
            onMore = { actions.fix(line.key, Fix(servings = stepServings(line.servings, up = true))) },
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            RoundIconButton(PosterIcons.Close, "Leave out ${food.name}", { actions.fix(line.key, Fix(removed = true)) })
        }
    }
    if (!line.sure) {
        Text("Check this. You said “${line.heard}”.", style = PosterType.label)
        if (line.choices.isNotEmpty()) {
            Chips {
                Chip(food.name, true, { actions.fix(line.key, Fix(foodId = food.id)) })
                line.choices.forEach { choice -> Chip(choice.name, false, { actions.fix(line.key, Fix(foodId = choice.id)) }) }
            }
        } else {
            Chips { Chip("It is right", false, { actions.fix(line.key, Fix(foodId = food.id)) }) }
        }
    }
}

@Composable
private fun Unknown(line: DraftLine, actions: FoodActions, onPanel: (FoodPanel?) -> Unit) {
    Text("“${line.heard}” is not in your food list yet.", style = PosterType.strong)
    Chips {
        line.choices.forEach { choice -> Chip(choice.name, false, { actions.fix(line.key, Fix(foodId = choice.id)) }) }
        Chip("Pick a food", false, { onPanel(FoodPanel.Link(line)) })
        Chip("New food", false, { onPanel(FoodPanel.NewFood(line = line)) })
        Chip("Leave out", false, { actions.fix(line.key, Fix(removed = true)) })
    }
}

/** Search results for one food, the ones he eats most first. */
@Composable
private fun Matches(foods: List<Food>, state: FoodState, onPanel: (FoodPanel?) -> Unit) {
    if (state.draft.isNotEmpty() && foods.isNotEmpty()) SheetHeading("Other foods")
    foods.forEach { f -> FoodRow(f, { onPanel(FoodPanel.Add(f)) }) { onPanel(editorFor(f, state)) } }
    Chips {
        Chip("Create “${state.searchTerm}” as a new food", false, { onPanel(FoodPanel.NewFood(name = state.searchTerm)) })
    }
}

@Composable
internal fun FoodRow(food: Food, onClick: () -> Unit, onEdit: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(food.name, style = PosterType.row)
            Text(
                "1 ${food.unit} · ${food.kcal.kcal()} kcal · ${food.protein.roundToInt()} g protein",
                style = PosterType.text(14.sp, 450), color = PosterTheme.colors.onSheetVariant,
            )
        }
        if (food.custom && onEdit != null) RoundIconButton(Icons.Rounded.Edit, "Edit ${food.name}", onEdit)
    }
}

/** Quick meals, the foods he logs most, and the way into his own foods. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Usual(state: FoodState, actions: FoodActions, onPanel: (FoodPanel?) -> Unit) {
    val c = PosterTheme.colors
    if (state.quick.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SheetHeading("Your usual", Modifier.weight(1f))
            TextButton(onClick = { onPanel(FoodPanel.QuickList) }) { Text("Edit") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
            state.quick.forEach { q ->
                Column(
                    Modifier.weight(1f).heightIn(min = 56.dp).background(c.mist, RoundedCornerShape(18.dp))
                        .clickable(onClickLabel = "Log ${q.meal.name}") { actions.logQuick(q.meal.id) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(q.meal.name, style = PosterType.text(17.sp, 600, 1.2f))
                    Text("${q.kcal.kcal()} kcal", style = PosterType.text(14.sp, 450), color = c.onSheetVariant)
                }
            }
        }
    }
    val frequent = state.foods.filter { it.useCount > 0 }.take(5)
    if (frequent.isNotEmpty()) {
        Chips { frequent.forEach { f -> Chip(f.name, false, { onPanel(FoodPanel.Add(f)) }) } }
    }
    FlowRow {
        val mine = state.foods.count { it.custom }
        TextButton(onClick = { onPanel(FoodPanel.MyFoods) }) { Text(if (mine == 0) "My foods" else "My foods ($mine)") }
        TextButton(onClick = { onPanel(FoodPanel.Recipe()) }) { Text("New recipe") }
        TextButton(onClick = { onPanel(FoodPanel.NewFood()) }) { Text("New food") }
    }
}

private val COPY_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

/** What was eaten on the shown day, by meal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DayList(state: FoodState, actions: FoodActions, onPanel: (FoodPanel?) -> Unit, onAddTo: (Meal) -> Unit) {
    val c = PosterTheme.colors
    HorizontalDivider(color = c.line)
    SheetHeading(if (state.isToday) "Eaten today" else "Eaten on ${state.shortDay()}")
    if (state.logs.isEmpty()) {
        Text("Nothing logged yet.", style = PosterType.detail)
    } else {
        Text(
            "${state.eaten.kcal()} kcal · protein ${state.protein.roundToInt()} g · " +
                "carbs ${state.logs.sumOf { it.carbs }.roundToInt()} g · fat ${state.logs.sumOf { it.fat }.roundToInt()} g",
            style = PosterType.detail, color = c.onSheetVariant,
        )
    }
    Meal.entries.forEach { meal ->
        val items = state.logs.filter { it.meal == meal }
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(meal.label, Modifier.weight(1f), style = PosterType.heading)
                if (items.isNotEmpty()) Text("${items.sumOf { it.kcal }.kcal()} kcal", style = PosterType.strong)
                TextButton(
                    onClick = { onAddTo(meal) },
                    modifier = Modifier.semantics { contentDescription = "Add to ${meal.label}" },
                ) { Text("Add") }
            }
            items.forEach { log -> key(log.id) { LogRow(log, actions) { onPanel(FoodPanel.Edit(log)) } } }
            FlowRow {
                if (items.isNotEmpty()) {
                    TextButton(onClick = { onPanel(saveAsQuick(meal, items)) }) { Text("Save as quick meal") }
                }
                if (state.dayBefore.any { it.meal == meal }) {
                    TextButton(onClick = { actions.copyMeal(meal) }) {
                        Text(
                            if (state.isToday) "Copy yesterday's ${meal.label.lowercase()}"
                            else "Copy ${meal.label.lowercase()} from ${state.day.minusDays(1).format(COPY_DAY)}",
                        )
                    }
                }
            }
        }
    }
}

/** Tap to change, swipe to delete. A screen reader gets delete as an action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogRow(log: FoodLog, actions: FoodActions, onClick: () -> Unit) {
    val c = PosterTheme.colors
    // The swipe state keeps its first callback; an edited amount must be the one that Undo puts back.
    val current by rememberUpdatedState(log)
    val swipe = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) actions.remove(current)
            value != SwipeToDismissBoxValue.Settled
        },
    )
    SwipeToDismissBox(
        state = swipe,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(c.mist).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterEnd) {
                Text("Delete", style = PosterType.strong)
            }
        },
    ) {
        Column(Modifier.background(c.sheet)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(onClickLabel = "Change", onClick = onClick)
                    .semantics { customActions = listOf(CustomAccessibilityAction("Delete") { actions.remove(log); true }) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(log.name, style = PosterType.row)
                    Text(amountText(log.servings, log.unit), style = PosterType.text(14.sp, 450), color = c.onSheetVariant)
                }
                Text("${log.kcal.kcal()} kcal", style = PosterType.detail, color = c.onSheetVariant)
            }
            HorizontalDivider(color = c.line)
        }
    }
}

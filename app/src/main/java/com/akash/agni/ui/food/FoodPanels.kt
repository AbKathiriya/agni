package com.akash.agni.ui.food

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.akash.agni.data.Food
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.domain.food.Draft
import com.akash.agni.domain.food.DraftLine
import com.akash.agni.domain.food.plainNumber
import com.akash.agni.domain.food.stepServings
import com.akash.agni.ui.poster.kcal
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import kotlin.math.roundToInt

/** A screen open on top of Food. */
sealed interface FoodPanel {
    data class Add(val food: Food) : FoodPanel
    data class Edit(val log: FoodLog) : FoodPanel
    /** [line] set: made from a line of the confirm list, which it then fills. */
    data class NewFood(val name: String = "", val line: DraftLine? = null) : FoodPanel
    data class EditFood(val food: Food) : FoodPanel
    data class Link(val line: DraftLine) : FoodPanel
    data object MyFoods : FoodPanel
    data object QuickList : FoodPanel
    /** [id] 0 is a new quick meal. */
    data class Quick(val id: Long, val name: String, val meal: Meal, val items: List<Pair<Long, Double>>) : FoodPanel
    data class Recipe(val food: Food? = null, val draft: RecipeDraft = RecipeDraft(food)) : FoodPanel
}

/** A recipe is edited by its ingredients; any other custom food by its numbers. */
internal fun editorFor(food: Food, state: FoodState): FoodPanel =
    if (food.id in state.recipes) FoodPanel.Recipe(food) else FoodPanel.EditFood(food)

internal fun saveAsQuick(meal: Meal, logs: List<FoodLog>) =
    FoodPanel.Quick(0, "My usual ${meal.label.lowercase()}", meal, logs.map { it.foodId to it.servings })

@Composable
internal fun FoodPanelView(panel: FoodPanel, state: FoodState, actions: FoodActions, onPanel: (FoodPanel?) -> Unit) {
    val close = { onPanel(null) }
    when (panel) {
        is FoodPanel.Add -> Amount(
            panel.food.name, panel.food.unit, panel.food.kcal, panel.food.protein, 1.0, state.addingTo ?: state.mealNow,
            confirm = if (state.isToday) "Add" else "Add to ${state.shortDay()}",
            onConfirm = { servings, meal -> actions.add(panel.food, meal, servings); close() },
            onDelete = null, onClose = close,
        )
        is FoodPanel.Edit -> Amount(
            panel.log.name, panel.log.unit, panel.log.kcalPer, panel.log.proteinPer, panel.log.servings, panel.log.meal,
            confirm = "Save",
            onConfirm = { servings, meal -> actions.change(panel.log, servings, meal); close() },
            onDelete = { actions.remove(panel.log); close() }, onClose = close,
        )
        is FoodPanel.NewFood -> FoodEditor(
            null, panel.line?.let { Draft.foodPhrase(it.heard) }?.replaceFirstChar { it.uppercase() } ?: panel.name,
            state, onClose = close, onDelete = null,
            onSave = { food ->
                if (panel.line != null) {
                    actions.createFor(panel.line, food)
                    close()
                } else {
                    // Straight on to the amount, so a new food needs no second search.
                    close()
                    actions.saveFood(food) { onPanel(FoodPanel.Add(it)) }
                }
            },
        )
        is FoodPanel.EditFood -> FoodEditor(
            panel.food, panel.food.name, state, onClose = close,
            onDelete = { actions.deleteFood(panel.food); close() },
            onSave = { actions.saveFood(it); close() },
        )
        is FoodPanel.Link -> LinkFood(panel.line, state, actions, onPanel)
        FoodPanel.MyFoods -> MyFoods(state, onPanel)
        FoodPanel.QuickList -> QuickList(state, onPanel)
        is FoodPanel.Quick -> QuickEditor(panel, state, actions, close)
        is FoodPanel.Recipe -> RecipeEditor(panel.food, panel.draft, state, actions, close)
    }
}

@Composable
private fun Amount(
    name: String,
    unit: String,
    kcalPer: Double,
    proteinPer: Double,
    servings0: Double,
    meal0: Meal,
    confirm: String,
    onConfirm: (Double, Meal) -> Unit,
    onDelete: (() -> Unit)?,
    onClose: () -> Unit,
) {
    var servings by rememberSaveable { mutableDoubleStateOf(servings0) }
    var meal by rememberSaveable { mutableStateOf(meal0) }
    Panel(
        name, onClose,
        footer = {
            PillButton(confirm, { onConfirm(servings, meal) }, Modifier.fillMaxWidth(), height = 56.dp)
            if (onDelete != null) PillButton("Remove", onDelete, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
        },
    ) {
        AmountStepper(
            servings, unit, name,
            onLess = { servings = stepServings(servings, up = false) },
            onMore = { servings = stepServings(servings, up = true) },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Text("${(kcalPer * servings).kcal()} kcal · ${(proteinPer * servings).roundToInt()} g protein", style = PosterType.strong)
        MealChips(meal) { meal = it }
    }
}

@Composable
private fun FoodEditor(
    existing: Food?,
    initialName: String,
    state: FoodState,
    onClose: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (Food) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: "katori") }
    var kcal by rememberSaveable { mutableStateOf(existing?.kcal?.let(::plainNumber).orEmpty()) }
    var protein by rememberSaveable { mutableStateOf(existing?.protein?.let(::plainNumber).orEmpty()) }
    var carbs by rememberSaveable { mutableStateOf(existing?.carbs?.let(::plainNumber).orEmpty()) }
    var fat by rememberSaveable { mutableStateOf(existing?.fat?.let(::plainNumber).orEmpty()) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    if (deleting && existing != null && onDelete != null) {
        DeleteFood(existing, state, onDelete) { deleting = false }
        return
    }
    val ready = name.isNotBlank() && kcal.number() != null
    Panel(
        if (existing == null) "New food" else "Edit food", onClose,
        footer = {
            PillButton(
                "Save",
                {
                    val base = existing ?: Food(name = "", category = "My foods", unit = "", kcal = 0.0, protein = 0.0, carbs = 0.0, fat = 0.0, custom = true)
                    onSave(
                        base.copy(
                            name = name.trim(), unit = unit.trim().ifBlank { "serving" }, kcal = kcal.number() ?: 0.0,
                            protein = protein.number() ?: 0.0, carbs = carbs.number() ?: 0.0, fat = fat.number() ?: 0.0,
                        )
                    )
                },
                Modifier.fillMaxWidth(), enabled = ready, height = 56.dp,
            )
        },
    ) {
        TextInput("Name", name, { name = it })
        TextInput("One serving is a (piece, katori, plate)", unit, { unit = it })
        NumberInput("Calories in one serving", kcal, { kcal = it })
        NumberInput("Protein, g", protein, { protein = it })
        NumberInput("Carbs, g (if you know)", carbs, { carbs = it })
        NumberInput("Fat, g (if you know)", fat, { fat = it })
        if (existing != null) Text("Changes apply from now on. Meals you already logged keep their numbers.", style = PosterType.detail)
        if (onDelete != null) TextButton(onClick = { deleting = true }) { Text("Delete food") }
    }
}

/** Asks before a custom food goes, and names the quick meals that would lose it. */
@Composable
internal fun DeleteFood(food: Food, state: FoodState, onDelete: () -> Unit, onKeep: () -> Unit) {
    val used = state.quick.filter { q -> q.items.any { it.food.id == food.id } }.map { it.meal.name }
    Panel(
        "Delete ${food.name}?", onKeep,
        footer = {
            PillButton("Delete", onDelete, Modifier.fillMaxWidth(), style = PillStyle.Danger, height = 56.dp)
            PillButton("Keep it", onKeep, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
        },
    ) {
        if (used.isNotEmpty()) {
            Text(
                "It is in ${if (used.size == 1) "a quick meal" else "${used.size} quick meals"}: ${used.joinToString()}. " +
                    "It will be taken out of ${if (used.size == 1) "it" else "them"}. A quick meal with nothing left is removed.",
                style = PosterType.strong,
            )
        }
        Text("It leaves search. Days you already logged keep their calories.", style = PosterType.detail)
    }
}

@Composable
private fun LinkFood(line: DraftLine, state: FoodState, actions: FoodActions, onPanel: (FoodPanel?) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    Panel("Which food is “${Draft.foodPhrase(line.heard)}”?", { onPanel(null) }) {
        TextInput("Search your foods", query, { query = it })
        state.foods.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.aliases.contains(query.trim(), true) }
            .take(30)
            .forEach { f -> FoodRow(f, { actions.link(line, f); onPanel(null) }) }
        PillButton("It is a new food", { onPanel(FoodPanel.NewFood(line = line)) }, Modifier.fillMaxWidth(), style = PillStyle.Mist)
    }
}

@Composable
private fun MyFoods(state: FoodState, onPanel: (FoodPanel?) -> Unit) {
    val mine = state.foods.filter { it.custom }.sortedBy { it.name.lowercase() }
    Panel(
        "My foods", { onPanel(null) },
        footer = {
            PillButton("New recipe", { onPanel(FoodPanel.Recipe()) }, Modifier.fillMaxWidth(), height = 56.dp)
            PillButton("New food", { onPanel(FoodPanel.NewFood()) }, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
        },
    ) {
        if (mine.isEmpty()) Text("Foods and recipes you make show up here.", style = PosterType.detail)
        mine.forEach { f ->
            FoodRow(f, { onPanel(editorFor(f, state)) }) { onPanel(editorFor(f, state)) }
            HorizontalDivider(color = PosterTheme.colors.line)
        }
    }
}

@Composable
private fun QuickList(state: FoodState, onPanel: (FoodPanel?) -> Unit) {
    Panel("Quick meals", { onPanel(null) }) {
        if (state.quick.isEmpty()) Text("Save a logged meal to see it here.", style = PosterType.detail)
        state.quick.forEach { q ->
            PillButton(
                q.meal.name,
                { onPanel(FoodPanel.Quick(q.meal.id, q.meal.name, q.meal.meal, q.items.map { it.food.id to it.servings })) },
                Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 56.dp,
            )
        }
    }
}

@Composable
private fun QuickEditor(panel: FoodPanel.Quick, state: FoodState, actions: FoodActions, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(panel.name) }
    var meal by rememberSaveable { mutableStateOf(panel.meal) }
    var items by rememberSaveable { mutableStateOf(panel.items) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val byId = state.foods.associateBy { it.id }
    val saved = state.quick.firstOrNull { it.meal.id == panel.id }?.meal

    if (deleting && saved != null) {
        Panel(
            "Delete ${saved.name}?", { deleting = false },
            footer = {
                PillButton("Delete", { actions.deleteQuick(saved); onClose() }, Modifier.fillMaxWidth(), style = PillStyle.Danger, height = 56.dp)
                PillButton("Keep it", { deleting = false }, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
            },
        ) { Text("The foods stay in your list, and logged days stay as they are.", style = PosterType.detail) }
        return
    }
    if (adding) {
        Panel("Add a food", { adding = false }) {
            TextInput("Search your foods", query, { query = it })
            state.foods.filter { query.isBlank() || it.name.contains(query.trim(), true) || it.aliases.contains(query.trim(), true) }
                .take(30)
                .forEach { f -> FoodRow(f, { items = items + (f.id to 1.0); adding = false; query = "" }) }
        }
        return
    }
    fun move(from: Int, to: Int) {
        items = items.toMutableList().apply { add(to, removeAt(from)) }
    }
    Panel(
        "Quick meal", onClose,
        footer = {
            PillButton(
                "Save quick meal",
                { actions.saveQuick(panel.id, name.trim(), meal, items); onClose() },
                Modifier.fillMaxWidth(), enabled = name.isNotBlank() && items.isNotEmpty(), height = 56.dp,
            )
        },
    ) {
        TextInput("Name", name, { name = it })
        MealChips(meal) { meal = it }
        items.forEachIndexed { i, (foodId, servings) ->
            val food = byId[foodId] ?: return@forEachIndexed
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(food.name, style = PosterType.strong)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AmountStepper(
                        servings, food.unit, food.name,
                        onLess = { items = items.mapIndexed { n, it -> if (n == i) foodId to stepServings(servings, false) else it } },
                        onMore = { items = items.mapIndexed { n, it -> if (n == i) foodId to stepServings(servings, true) else it } },
                    )
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${(food.kcal * servings).kcal()} kcal", Modifier.weight(1f), style = PosterType.detail)
                    if (i > 0) RoundIconButton(Icons.Rounded.KeyboardArrowUp, "Move ${food.name} up", { move(i, i - 1) })
                    if (i < items.lastIndex) RoundIconButton(Icons.Rounded.KeyboardArrowDown, "Move ${food.name} down", { move(i, i + 1) })
                    RoundIconButton(PosterIcons.Close, "Remove ${food.name}", { items = items.filterIndexed { n, _ -> n != i } })
                }
                HorizontalDivider(color = PosterTheme.colors.line)
            }
        }
        PillButton("Add a food", { adding = true }, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
        if (saved != null) TextButton(onClick = { deleting = true }, modifier = Modifier.padding(top = 4.dp)) { Text("Delete quick meal") }
    }
}

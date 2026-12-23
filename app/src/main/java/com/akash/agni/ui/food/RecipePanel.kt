package com.akash.agni.ui.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.akash.agni.data.Food
import com.akash.agni.data.RecipeItem
import com.akash.agni.domain.food.Ingredient
import com.akash.agni.domain.food.Nutrition
import com.akash.agni.domain.food.RawFood
import com.akash.agni.domain.food.RawFoods
import com.akash.agni.domain.food.Recipes
import com.akash.agni.domain.food.plainNumber
import com.akash.agni.ui.components.kcal
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import kotlin.math.roundToInt

private fun RecipeItem.ingredient() = Ingredient(name, amount, unit, Nutrition(kcal, protein, carbs, fat))

/** One row of the recipe: the ingredient as added, and the amount as typed now. */
private data class Line(val base: Ingredient, val amount: String) {
    val now: Ingredient get() = base.withAmount(amount.number() ?: 0.0)
}

private fun line(i: Ingredient) = Line(i, plainNumber(i.amount))

/** "One katori of my shaak": what goes in the pot and how many katoris come out. */
@Composable
internal fun RecipeEditor(food: Food?, state: FoodState, actions: FoodActions, onClose: () -> Unit) {
    val stored = food?.let { state.recipes[it.id] }.orEmpty()
    var name by remember { mutableStateOf(food?.name.orEmpty()) }
    var makes by remember { mutableStateOf(stored.firstOrNull()?.makes?.let(::plainNumber).orEmpty()) }
    var lines by remember { mutableStateOf(stored.map { line(it.ingredient()) }) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    if (deleting && food != null) {
        DeleteFood(food, state, { actions.deleteFood(food); onClose() }) { deleting = false }
        return
    }
    if (adding) {
        AddIngredient(state, onAdd = { lines = lines + line(it); adding = false }, onClose = { adding = false })
        return
    }
    val items = lines.map { it.now }.filter { it.amount > 0 }
    val per = Recipes.perKatori(items, makes.number() ?: 0.0)
    Panel(
        if (food == null) "New recipe" else "Edit recipe", onClose,
        footer = {
            Text(
                per?.let {
                    "One katori: ${it.kcal.kcal()} kcal · ${it.protein.roundToInt()} g protein · " +
                        "${it.carbs.roundToInt()} g carbs · ${it.fat.roundToInt()} g fat"
                } ?: "Add ingredients and the number of katoris.",
                style = PosterType.strong,
            )
            PillButton(
                "Save recipe",
                { actions.saveRecipe(food?.id ?: 0, name.trim(), makes.number() ?: 0.0, items); onClose() },
                Modifier.fillMaxWidth(), enabled = name.isNotBlank() && per != null, height = 56.dp,
            )
        },
    ) {
        TextInput("Name, for example my bhindi shaak", name, { name = it })
        NumberInput("How many katoris does the pot make?", makes, { makes = it })
        lines.forEachIndexed { i, l ->
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.base.name, style = PosterType.strong)
                        Text("${l.now.total.kcal.kcal()} kcal", style = PosterType.detail, color = PosterTheme.colors.onSheetVariant)
                    }
                    NumberInput(
                        l.base.unit, l.amount,
                        { next -> lines = lines.mapIndexed { n, old -> if (n == i) old.copy(amount = next) else old } },
                        Modifier.weight(.7f).padding(start = 8.dp),
                    )
                    RoundIconButton(PosterIcons.Close, "Remove ${l.base.name}", { lines = lines.filterIndexed { n, _ -> n != i } })
                }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = PosterTheme.colors.line)
            }
        }
        PillButton("Add an ingredient", { adding = true }, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
        Text("Spices and salt add next to nothing, so you can leave them out.", style = PosterType.detail)
        if (food != null) {
            Text("Days you already logged keep their numbers.", style = PosterType.detail)
            TextButton(onClick = { deleting = true }) { Text("Delete food") }
        }
    }
}

private sealed interface Pick {
    data class Raw(val food: RawFood) : Pick
    data class Listed(val food: Food) : Pick
    data object Typed : Pick
}

/** Raw ingredients first, then his foods, and typing it in for anything else. */
@Composable
private fun AddIngredient(state: FoodState, onAdd: (Ingredient) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<Pick?>(null) }
    when (val p = pick) {
        null -> Panel("Add an ingredient", onClose) {
            TextInput("Search", query, { query = it })
            PillButton("Type it in", { pick = Pick.Typed }, Modifier.fillMaxWidth(), style = PillStyle.Mist, height = 48.dp)
            RawFoods.search(query).forEach { raw ->
                Column(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { pick = Pick.Raw(raw) }.padding(vertical = 6.dp)) {
                    Text(raw.name, style = PosterType.row)
                    Text("${raw.per100.kcal.kcal()} kcal in 100 g", style = PosterType.detail, color = PosterTheme.colors.onSheetVariant)
                }
            }
            if (query.isNotBlank()) {
                state.foods.filter { it.name.contains(query.trim(), true) || it.aliases.contains(query.trim(), true) }
                    .take(15)
                    .forEach { f -> FoodRow(f, { pick = Pick.Listed(f) }) }
            }
        }
        is Pick.Raw -> RawAmount(p.food, onAdd) { pick = null }
        is Pick.Listed -> ListedAmount(p.food, onAdd) { pick = null }
        Pick.Typed -> TypedIngredient(onAdd) { pick = null }
    }
}

@Composable
private fun AmountFooter(enabled: Boolean, onAdd: () -> Unit) {
    PillButton("Add to recipe", onAdd, Modifier.fillMaxWidth(), enabled = enabled, height = 56.dp)
}

@Composable
private fun RawAmount(raw: RawFood, onAdd: (Ingredient) -> Unit, onClose: () -> Unit) {
    var unit by remember { mutableStateOf(raw.units.first()) }
    var amount by remember { mutableStateOf("") }
    val made = amount.number()?.takeIf { it > 0 }?.let { raw.ingredient(it, unit) }
    Panel(raw.name, onClose, footer = { AmountFooter(made != null) { made?.let(onAdd) } }) {
        NumberInput("How much ($unit)", amount, { amount = it })
        if (raw.units.size > 1) Chips { raw.units.forEach { u -> Chip(u, u == unit, { unit = u }) } }
        made?.let { Text("${it.total.kcal.kcal()} kcal · ${it.total.protein.roundToInt()} g protein", style = PosterType.strong) }
    }
}

@Composable
private fun ListedAmount(food: Food, onAdd: (Ingredient) -> Unit, onClose: () -> Unit) {
    var amount by remember { mutableStateOf("1") }
    val made = amount.number()?.takeIf { it > 0 }?.let {
        Ingredient(food.name, it, food.unit, Nutrition(food.kcal, food.protein, food.carbs, food.fat) * it)
    }
    Panel(food.name, onClose, footer = { AmountFooter(made != null) { made?.let(onAdd) } }) {
        NumberInput("How many times ${food.unit}", amount, { amount = it })
        made?.let { Text("${it.total.kcal.kcal()} kcal · ${it.total.protein.roundToInt()} g protein", style = PosterType.strong) }
    }
}

@Composable
private fun TypedIngredient(onAdd: (Ingredient) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("g") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    val made = amount.number()?.takeIf { it > 0 && name.isNotBlank() && kcal.number() != null }?.let {
        Ingredient(
            name.trim(), it, unit,
            Nutrition(kcal.number() ?: 0.0, protein.number() ?: 0.0, carbs.number() ?: 0.0, fat.number() ?: 0.0),
        )
    }
    Panel("Type an ingredient", onClose, footer = { AmountFooter(made != null) { made?.let(onAdd) } }) {
        TextInput("Name", name, { name = it })
        NumberInput("How much ($unit)", amount, { amount = it })
        Chips { listOf("g", "tbsp", "piece").forEach { u -> Chip(u, u == unit, { unit = u }) } }
        Text("For that whole amount:", style = PosterType.detail)
        NumberInput("Calories", kcal, { kcal = it })
        NumberInput("Protein, g", protein, { protein = it })
        NumberInput("Carbs, g", carbs, { carbs = it })
        NumberInput("Fat, g", fat, { fat = it })
    }
}

package com.akash.agni.ui.you

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.akash.agni.data.GoalType
import com.akash.agni.data.Reward
import com.akash.agni.data.Settings
import com.akash.agni.data.oneDp
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.week.PickChip

private fun toDisplay(type: GoalType, stored: Double, st: Settings) = when (type) {
    GoalType.WAIST_DOWN_IN -> st.lengthUnit.fromIn(stored)
    GoalType.WEIGHT_DOWN_KG -> st.weightUnit.fromKg(stored)
    else -> stored
}

private fun fromDisplay(type: GoalType, shown: Double, st: Settings) = when (type) {
    GoalType.WAIST_DOWN_IN -> st.lengthUnit.toIn(shown)
    GoalType.WEIGHT_DOWN_KG -> st.weightUnit.toKg(shown)
    else -> shown
}

private fun unitLabel(type: GoalType, st: Settings) = when (type) {
    GoalType.WAIST_DOWN_IN -> st.lengthUnit.label
    GoalType.WEIGHT_DOWN_KG -> st.weightUnit.label
    GoalType.STREAK_DAYS -> "days"
    GoalType.WORKOUTS -> "workouts"
}

/** Add or edit one of your rewards. [onDelete] is null for a new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RewardDialog(reward: Reward, st: Settings, onSave: (Reward) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(rewardName(reward.title).orEmpty()) }
    var type by rememberSaveable { mutableStateOf(reward.goalType) }
    val initialTarget = rememberSaveable { toDisplay(reward.goalType, reward.target, st).oneDp() }
    var target by rememberSaveable { mutableStateOf(initialTarget) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reward.id == 0L) "New reward" else "Edit reward") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    title, { title = it }, label = { Text("Your reward, like new running shoes") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text("Goal", style = PosterType.strong)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalType.entries.forEach { PickChip(it.label, it == type, { type = it }) }
                }
                OutlinedTextField(
                    target, { v -> target = v.filter { it.isDigit() || it == '.' } },
                    label = { Text("Target") }, suffix = { Text(unitLabel(type, st)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete reward") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // Untouched target keeps its exact stored value (no unit round-trip drift).
                val t = if (type == reward.goalType && target == initialTarget) reward.target
                else target.toDoubleOrNull()?.takeIf { it > 0 }?.let { fromDisplay(type, it, st) } ?: return@TextButton
                val changedGoal = type != reward.goalType || t != reward.target
                onSave(
                    reward.copy(
                        title = title.trim().ifBlank { "Treat yourself" }, goalType = type, target = t,
                        unlockedDay = if (changedGoal) null else reward.unlockedDay,
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

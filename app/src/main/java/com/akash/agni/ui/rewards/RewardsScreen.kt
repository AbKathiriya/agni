package com.akash.agni.ui.rewards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.rounded.LocalFireDepartment
import com.akash.agni.domain.Snapshot
import com.akash.agni.ui.components.SectionLabel
import com.akash.agni.ui.components.topGlow
import com.akash.agni.ui.components.IconBadge
import com.akash.agni.ui.theme.Agni
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.AppContainer
import com.akash.agni.container
import com.akash.agni.data.GoalType
import com.akash.agni.data.Reward
import com.akash.agni.data.Settings
import com.akash.agni.data.length
import com.akash.agni.data.oneDp
import com.akash.agni.data.weight
import com.akash.agni.domain.DayStatus
import com.akash.agni.domain.RewardProgress
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.ChipRow
import com.akash.agni.ui.components.Muted
import com.akash.agni.ui.components.NumberField
import com.akash.agni.ui.components.ProgressBar
import com.akash.agni.ui.components.Ring
import com.akash.agni.ui.components.commas
import com.akash.agni.ui.components.short
import com.akash.agni.ui.theme.NumberStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

class RewardsViewModel(private val c: AppContainer) : ViewModel() {
    val snapshot = c.engine.snapshot().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(reward: Reward) = viewModelScope.launch {
        if (reward.id == 0L) c.db.rewards().insert(reward) else c.db.rewards().update(reward)
    }

    fun delete(reward: Reward) = viewModelScope.launch { c.db.rewards().delete(reward) }
}

@Composable
fun RewardsScreen() {
    val c = LocalContext.current.container
    val vm: RewardsViewModel = viewModel { RewardsViewModel(c) }
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Reward?>(null) }
    val s = snap ?: return

    RewardsContent(
        s,
        onEdit = { editing = it },
        onAdd = { editing = Reward(title = "", goalType = GoalType.WAIST_DOWN_IN, target = 1.0, createdDay = LocalDate.now().toEpochDay()) },
    )

    editing?.let { r ->
        RewardDialog(
            reward = r,
            st = s.settings,
            onSave = { vm.save(it); editing = null },
            onDelete = if (r.id != 0L) ({ vm.delete(r); editing = null }) else null,
            onDismiss = { editing = null },
        )
    }
}

/** Rewards layout without data loading (previewable / screenshot-tested). */
@Composable
fun RewardsContent(s: Snapshot, onEdit: (Reward) -> Unit = {}, onAdd: () -> Unit = {}) {
    val ac = Agni.colors
    Column(
        Modifier.fillMaxSize().topGlow().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Rewards", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 4.dp))

        AgniCard(padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Ring(s.level.progress, 104.dp, 10.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SectionLabel("Level")
                        Text("${s.level.level}", style = NumberStyle.copy(fontSize = 40.sp, lineHeight = 42.sp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s.level.name, style = MaterialTheme.typography.titleLarge)
                    Text("${s.level.totalXp.commas()} XP", style = MaterialTheme.typography.titleSmall, color = ac.gold)
                    Muted("${s.level.toNext.commas()} XP to level ${s.level.level + 1}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        AgniCard(padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBadge(Icons.Rounded.Restaurant, MaterialTheme.colorScheme.primary, size = 30.dp)
                SectionLabel("Calorie bank")
            }
            Text(s.settings.treatName, style = MaterialTheme.typography.headlineSmall)
            ProgressBar(s.treatProgress, height = 10.dp)
            val banked = s.bank.coerceAtLeast(0)
            Text(
                when {
                    s.bank < 0 -> "You're ${abs(s.bank).commas()} kcal over for the week. A lighter day or two gets you back."
                    banked >= s.settings.treatKcal -> "${banked.commas()} kcal banked. ${s.settings.treatName} fits this week. Enjoy it."
                    else -> "${banked.commas()} of ${s.settings.treatKcal.commas()} kcal banked. Eat a little under target on weekdays and it fits."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Muted("Resets every Monday. Change the treat in Settings.", style = MaterialTheme.typography.bodySmall)
        }

        AgniCard(padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.LocalFireDepartment, ac.gold, size = 30.dp)
                Row(Modifier.weight(1f).padding(start = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text("${s.streak}", style = NumberStyle.copy(fontSize = 30.sp))
                    Muted(" day streak", Modifier.padding(bottom = 4.dp))
                }
                Row(
                    Modifier.clip(CircleShape).background(ac.protein.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AcUnit, null, tint = ac.protein, modifier = Modifier.size(16.dp))
                    Text(" ${s.freezes} " + if (s.freezes == 1) "freeze" else "freezes", color = ac.protein, style = MaterialTheme.typography.labelLarge)
                }
            }
            Calendar(s.history, s.today)
            Muted(
                "On track = food logged, within calories, workout done on training days. Freezes cover a missed day; " +
                    "you earn one every 7 days on track (max 3).",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Text("Milestones", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onAdd) { Text("+ Add") }
        }
        AgniCard(padding = 8.dp) {
            s.rewards.forEachIndexed { i, rp ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                MilestoneRow(rp, s.settings, onClick = { onEdit(rp.reward) })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Calendar(history: List<DayStatus>, today: LocalDate) {
    // Pad to start on Monday so columns line up with weekdays.
    val first = history.firstOrNull()?.day ?: return
    val pad = first.dayOfWeek.value - 1
    val cells: List<DayStatus?> = List(pad) { null } + history
    val ac = Agni.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Muted(it, style = MaterialTheme.typography.labelSmall) }
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    val shape = RoundedCornerShape(10.dp)
                    val base = Modifier.weight(1f).aspectRatio(1f).clip(shape)
                    val isToday = d?.day == today
                    when {
                        d == null -> Box(base)
                        d.onTrack -> Box(base.background(ac.ember))
                        d.usedFreeze -> Box(base.background(ac.protein.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AcUnit, contentDescription = "Freeze used", tint = ac.protein, modifier = Modifier.size(14.dp))
                        }
                        isToday -> Box(base.border(1.5.dp, MaterialTheme.colorScheme.primary, shape))
                        else -> Box(base.background(MaterialTheme.colorScheme.surfaceVariant))
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestoneRow(rp: RewardProgress, st: Settings, onClick: () -> Unit) {
    val r = rp.reward
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (r.unlockedDay != null) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Agni.colors.ember), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Agni.colors.onEmber)
            }
        } else {
            Ring(rp.fraction, 44.dp, 5.dp) {
                Text("${(rp.fraction * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(goalLabel(r, st), style = MaterialTheme.typography.titleSmall)
            Muted(
                (if (r.unlockedDay != null) "Unlocked: " else "") + r.title +
                    if (r.unlockedDay == null) " · ${amount(r.goalType, rp.current, st)} of ${amount(r.goalType, r.target, st)}" else "",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Goal amounts are stored in inches / kg; shown in your chosen units. */
private fun amount(type: GoalType, stored: Double, st: Settings) = when (type) {
    GoalType.WAIST_DOWN_IN -> st.length(stored)
    GoalType.WEIGHT_DOWN_KG -> st.weight(stored)
    else -> stored.short() + type.unit
}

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
    else -> type.unit.trim()
}

private fun goalLabel(r: Reward, st: Settings) = when (r.goalType) {
    GoalType.WAIST_DOWN_IN -> "−${st.length(r.target)} waist"
    GoalType.WEIGHT_DOWN_KG -> "−${st.weight(r.target)}"
    GoalType.STREAK_DAYS -> "${r.target.roundToInt()}-day streak"
    GoalType.WORKOUTS -> "${r.target.roundToInt()} workouts"
}

@Composable
private fun RewardDialog(reward: Reward, st: Settings, onSave: (Reward) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(if (reward.title.startsWith("Tap to")) "" else reward.title) }
    var type by remember { mutableStateOf(reward.goalType) }
    val initialTarget = remember { toDisplay(reward.goalType, reward.target, st).oneDp() }
    var target by remember { mutableStateOf(initialTarget) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reward.id == 0L) "New milestone" else "Edit milestone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Your reward (e.g. new running shoes)") }, singleLine = true)
                Muted("Goal")
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ChipRow(listOf(GoalType.WAIST_DOWN_IN, GoalType.WEIGHT_DOWN_KG), type, { it.label }, { type = it })
                    ChipRow(listOf(GoalType.STREAK_DAYS, GoalType.WORKOUTS), type, { it.label }, { type = it })
                }
                NumberField("Target", target, { target = it }, suffix = unitLabel(type, st))
                if (onDelete != null) {
                    OutlinedButton(onClick = onDelete) { Text("Delete milestone", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // Untouched target keeps its exact stored value (no unit round-trip drift).
                val t = if (type == reward.goalType && target == initialTarget) reward.target
                else target.toDoubleOrNull()?.let { fromDisplay(type, it, st) } ?: return@TextButton
                val changedGoal = type != reward.goalType || t != reward.target
                onSave(
                    reward.copy(
                        title = title.ifBlank { "Treat yourself" }, goalType = type, target = t,
                        unlockedDay = if (changedGoal) null else reward.unlockedDay,
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

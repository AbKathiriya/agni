package com.akash.agni.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.akash.agni.container
import com.akash.agni.data.Plan
import com.akash.agni.data.weight
import com.akash.agni.data.weightDelta
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Tip
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.ui.coach.CoachCard
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.AnimatedCount
import com.akash.agni.ui.components.EmberButton
import com.akash.agni.ui.components.Muted
import com.akash.agni.ui.components.ProgressBar
import com.akash.agni.ui.components.Ring
import com.akash.agni.ui.components.SectionLabel
import com.akash.agni.ui.components.StatTile
import com.akash.agni.ui.components.topGlow
import com.akash.agni.ui.components.commas
import com.akash.agni.ui.goTab
import com.akash.agni.ui.startWorkout
import com.akash.agni.ui.theme.Agni
import com.akash.agni.ui.theme.NumberStyle
import com.akash.agni.ui.workout.ChangeDaySheet
import com.akash.agni.ui.workout.LogActivityDialog
import com.akash.agni.update.UpdateCard
import com.akash.agni.workout.ResumeCard
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TodayScreen(nav: NavHostController) {
    val c = LocalContext.current.container
    val vm: TodayViewModel = viewModel { TodayViewModel(c) }
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val health by vm.health.collectAsStateWithLifecycle()
    val connected by vm.connected.collectAsStateWithLifecycle()
    val tips by vm.tips.collectAsStateWithLifecycle()
    var changingToday by remember { mutableStateOf(false) }
    var loggingToday by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    LaunchedEffect(Unit) { vm.refresh() }

    val s = snap ?: return
    TodayContent(
        s = s, health = health, connected = connected, tips = tips,
        onLevel = { nav.goTab("rewards") },
        onSettings = { nav.navigate("settings") },
        onStart = { id -> nav.startWorkout(id) },
        onPlan = { nav.goTab("workout") },
        onChange = { changingToday = true },
        onLog = { loggingToday = true },
        onSeeAllTips = { nav.navigate("coach") },
        banner = {
            ResumeCard(onResume = { nav.startWorkout(it) })
            UpdateCard(manual = false)
        },
    )
    if (changingToday) ChangeDaySheet(s.today, s.settings.planOverrides, onDismiss = { changingToday = false })
    if (loggingToday) {
        LogActivityDialog(
            initialName = s.todaysWorkout?.takeIf { it.id == Plan.activity.id }?.title ?: "Badminton",
            weightKg = s.currentWeight,
            onDismiss = { loggingToday = false },
        )
    }
}

/** The Today layout with no data loading, so it can be previewed and screenshot-tested. */
@Composable
fun TodayContent(
    s: Snapshot,
    health: HealthConnectManager.Today?,
    connected: Boolean,
    tips: List<Tip>,
    onLevel: () -> Unit = {},
    onSettings: () -> Unit = {},
    onStart: (String) -> Unit = {},
    onPlan: () -> Unit = {},
    onChange: () -> Unit = {},
    onLog: () -> Unit = {},
    onSeeAllTips: () -> Unit = {},
    banner: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().topGlow().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Header(s, onLevel, onSettings)
        banner()

        if (!connected) {
            AgniCard(color = MaterialTheme.colorScheme.secondaryContainer, onClick = onSettings) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Sync, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Column(Modifier.weight(1f)) {
                        Text("Connect Samsung Health", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text("Steps, heart rate and calories from your Galaxy Watch", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }

        CalorieHero(s, burned = health?.activeKcal)
        StatsGrid(s, health)
        WorkoutCard(s, onStart, onPlan, onChange, onLog)
        CoachCard(tips, onSeeAll = onSeeAllTips)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Header(s: Snapshot, onLevel: () -> Unit, onSettings: () -> Unit) {
    val greeting = when (LocalTime.now().hour) {
        in 4..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionLabel(s.today.format(DateTimeFormatter.ofPattern("EEEE, d MMM")))
            Text("$greeting,\nAkash", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        }
        Surface(onClick = onLevel, shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
            Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = Agni.colors.gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Lv ${s.level.level}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = onSettings,
            colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surface),
        ) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
    }
}

@Composable
private fun CalorieHero(s: Snapshot, burned: Double?) {
    val over = s.left < 0
    val c = Agni.colors
    AgniCard(padding = 22.dp) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Ring(
                fraction = (s.eaten / s.target).toFloat(),
                size = 208.dp, stroke = 16.dp,
                color = if (over) MaterialTheme.colorScheme.error else Color.Unspecified,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCount(abs(s.left), NumberStyle.copy(fontSize = 48.sp, lineHeight = 52.sp))
                    Muted(if (over) "kcal over" else "kcal left", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        // Shown burn never drops below what today's logged workouts burned.
        val shown = maxOf(burned ?: 0.0, s.todayWorkoutKcal)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            HeroStat("Eaten", s.eaten.roundToInt().commas(), c.emberColors[1], Modifier.weight(1f))
            HeroStat("Target", s.target.commas(), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            HeroStat("Burned", if (burned == null && s.todayWorkoutKcal == 0.0) "—" else shown.roundToInt().commas(), c.steps, Modifier.weight(1f))
        }

        Spacer(Modifier.height(2.dp))
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Weekly bank", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(
                    (if (s.bank >= 0) "+" else "−") + abs(s.bank).commas() + " kcal",
                    color = if (s.bank >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            ProgressBar(s.treatProgress)
            val need = s.settings.treatKcal - s.bank
            Muted(
                if (need <= 0) "${s.settings.treatName} is covered. Enjoy it, guilt-free."
                else "${need.commas()} kcal more this week unlocks ${s.settings.treatName}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, accent: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = NumberStyle.copy(fontSize = 22.sp), textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(6.dp))
            Muted(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun StatsGrid(s: Snapshot, health: HealthConnectManager.Today?) {
    val c = Agni.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Streak", Modifier.weight(1f).fillMaxHeight(), Icons.Rounded.LocalFireDepartment, c.gold) {
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCount(s.streak, NumberStyle.copy(fontSize = 30.sp))
                    Muted(if (s.streak == 1) " day" else " days", Modifier.padding(bottom = 4.dp))
                }
                Muted("${s.freezes} " + (if (s.freezes == 1) "freeze" else "freezes") + " saved", style = MaterialTheme.typography.bodySmall)
            }
            StatTile("Protein", Modifier.weight(1f).fillMaxHeight(), Icons.Rounded.Egg, c.protein) {
                Row(verticalAlignment = Alignment.Bottom) {
                    AnimatedCount(s.protein.roundToInt(), NumberStyle.copy(fontSize = 30.sp))
                    Muted(" / ${s.settings.proteinTarget} g", Modifier.padding(bottom = 4.dp))
                }
                ProgressBar((s.protein / s.settings.proteinTarget).toFloat(), color = c.protein, height = 6.dp)
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Steps", Modifier.weight(1f).fillMaxHeight(), Icons.AutoMirrored.Rounded.DirectionsWalk, c.steps) {
                val steps = health?.steps
                if (steps == null) Text("—", style = NumberStyle.copy(fontSize = 30.sp))
                else AnimatedCount(steps.toInt(), NumberStyle.copy(fontSize = 30.sp))
                ProgressBar(((steps ?: 0L).toFloat() / s.settings.stepGoal), color = c.steps, height = 6.dp)
            }
            StatTile("Weight", Modifier.weight(1f).fillMaxHeight(), Icons.Rounded.MonitorWeight, MaterialTheme.colorScheme.primary) {
                Text(s.settings.weight(s.currentWeight), style = NumberStyle.copy(fontSize = 26.sp))
                val delta = s.currentWeight - s.settings.startWeightKg
                Muted(
                    if (abs(delta) < 0.05) "Starting point" else "${s.settings.weightDelta(delta)} since start",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text,
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DoneRow() {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(Agni.colors.success.copy(alpha = 0.14f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = Agni.colors.success)
        Spacer(Modifier.width(8.dp))
        Text("Done for today", style = MaterialTheme.typography.titleSmall, color = Agni.colors.success)
    }
}

@Composable
private fun WorkoutCard(s: Snapshot, onStart: (String) -> Unit, onPlan: () -> Unit, onChange: () -> Unit, onLog: () -> Unit) {
    val w = s.todaysWorkout
    AgniCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Today's workout", Modifier.weight(1f))
            TextButton(onClick = onChange) { Text("Change") }
        }
        if (w == null) {
            Text("Rest day", style = MaterialTheme.typography.headlineSmall)
            Muted("Recovery matters. A relaxed walk still counts toward your steps.")
            EmberButton("See the week", onPlan)
            return@AgniCard
        }
        Text(w.title, style = MaterialTheme.typography.headlineSmall)
        if (w.id == Plan.activity.id) {
            if (s.workoutDoneToday) DoneRow()
            else {
                Muted("Start a workout on your watch while you play and it'll come in automatically. No watch? Log it when you're done.")
                EmberButton("Log it manually", onLog)
            }
            return@AgniCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag("${w.minutes} min")
            Tag("${w.blocks.size} " + if (w.blocks.size == 1) "block" else "exercises")
            Tag("+${w.xp} XP")
        }
        Spacer(Modifier.height(2.dp))
        if (s.workoutDoneToday) DoneRow()
        else EmberButton("Start workout", { onStart(w.id) }, icon = Icons.Rounded.PlayArrow)
    }
}

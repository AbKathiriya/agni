package com.akash.agni.ui.week

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.WorkoutSession
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.DayBand
import com.akash.agni.ui.poster.DayState
import com.akash.agni.ui.poster.DayTile
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterNavBar
import com.akash.agni.ui.poster.PosterPage
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetHeading
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** What the Week screen can ask for. */
data class WeekCallbacks(
    val onTab: (PosterTab) -> Unit = {},
    val onDay: (DayRow) -> Unit = {},
    val onLog: () -> Unit = {},
    val onWorkout: (HistoryItem) -> Unit = {},
    val onExercise: (String) -> Unit = {},
)

@Composable
fun WeekTab(nav: AppNav) {
    val c = LocalContext.current.container
    val vm: WeekViewModel = viewModel { WeekViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val weightKg by vm.weightKg.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var changing by rememberSaveable { mutableStateOf<Long?>(null) }
    var openWorkout by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<WorkoutSession?>(null) }
    var logging by rememberSaveable { mutableStateOf(false) }

    val s = state
    PosterTheme(s?.days?.firstOrNull()?.kind ?: DayKind.LEGS, LocalDark.current) {
        WeekContent(
            s,
            WeekCallbacks(
                onTab = nav::tab,
                onDay = { openDay = it.date.toEpochDay() },
                onLog = { logging = true },
                onWorkout = { openWorkout = it.session.id },
                onExercise = nav::guide,
            ),
        )

        s?.days?.firstOrNull { it.date.toEpochDay() == openDay }?.let { day ->
            DaySheet(
                day,
                onDismiss = { openDay = null },
                onExercise = { openDay = null; nav.guide(it) },
                onStart = { openDay = null; nav.player(Plan.valueOf(day.planned)) },
                onChange = { openDay = null; changing = day.date.toEpochDay() },
                onLog = { openDay = null; logging = true },
            )
        }
        s?.history?.firstOrNull { it.session.id == openWorkout }?.let { item ->
            WorkoutSheet(item, onDismiss = { openWorkout = null }, onDelete = { openWorkout = null; deleting = item.session })
        }
        deleting?.let { session ->
            val item = s?.history?.firstOrNull { it.session.id == session.id }
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Delete this workout?") },
                text = {
                    Text(
                        "${session.title}${item?.let { " on ${it.at}" }.orEmpty()} will be removed from your history, streak and XP." +
                            if (session.imported) " It stays in ${session.source}." else " This can't be undone.",
                    )
                },
                confirmButton = { TextButton(onClick = { vm.delete(session); deleting = null }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            )
        }
        if (logging) LogActivityDialog(vm.activityName(), weightKg, onDismiss = { logging = false })
    }
    changing?.let { ChangeDaySheet(LocalDate.ofEpochDay(it), onDismiss = { changing = null }) }
}

/** The Week screen without data loading. */
@Composable
fun WeekContent(state: WeekState?, callbacks: WeekCallbacks) {
    val c = PosterTheme.colors
    PosterPage(
        header = { WeekHeader(state, callbacks.onLog) },
        bottomBar = { PosterNavBar(PosterTab.WEEK, callbacks.onTab) },
        contentPadding = PaddingValues(0.dp),
        contentArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (state == null) return@PosterPage
        Column(verticalArrangement = Arrangement.spacedBy((-24).dp)) {
            state.days.forEachIndexed { i, day ->
                DayBand(
                    day.kind, day.shortDay, day.title, day.time.orEmpty(),
                    detail = day.done ?: day.detail,
                    first = i == 0,
                    height = if (i == 0) 156.dp else 92.dp,
                    onClick = { callbacks.onDay(day) },
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(state.planLine, style = PosterType.row, color = c.onSheetVariant)
            History(state.history, callbacks)
            if (state.steps.isNotEmpty()) Steps(state.steps, state.stepGoal)
            Library(callbacks.onExercise)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekHeader(state: WeekState?, onLog: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            PosterTitle("Your week", Modifier.fillMaxWidth(.6f), size = 58.sp, maxLines = 1, lineHeight = .88f)
            if (state?.days?.any { it.time != null } == true) {
                Text(
                    "Times come from your last 8 weeks.", Modifier.padding(top = 6.dp),
                    style = PosterType.detail, color = PosterTheme.colors.onSheetVariant,
                )
            }
        }
        PillButton("Log activity", onLog, style = PillStyle.Mist, height = 44.dp, fontSize = 17.sp, padding = 18.dp)
    }
}

private const val FIRST_WORKOUTS = 5

@Composable
private fun History(items: List<HistoryItem>, callbacks: WeekCallbacks) {
    val c = PosterTheme.colors
    var all by rememberSaveable { mutableStateOf(false) }
    Column {
        SheetHeading("Recent workouts")
        if (items.isEmpty()) {
            Text(
                "Finished workouts show up here, from Agni, your watch or added by hand.",
                Modifier.padding(top = 6.dp), style = PosterType.detail, color = c.onSheetVariant,
            )
        }
        (if (all) items else items.take(FIRST_WORKOUTS)).forEach { item ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Show details") { callbacks.onWorkout(item) }
                    .semantics(mergeDescendants = true) {},
            ) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text(item.title, style = PosterType.strong)
                    Text(item.summary, style = PosterType.label, color = c.onSheetVariant)
                    Text(
                        listOf(item.stats, item.source).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = PosterType.label, color = c.onSheetVariant,
                    )
                }
                HorizontalDivider(color = c.line)
            }
        }
        if (items.size > FIRST_WORKOUTS) {
            TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${items.size}") }
        }
    }
}

@Composable
private fun Steps(days: List<Pair<LocalDate, Long>>, goal: Int) {
    val c = PosterTheme.colors
    val number = NumberFormat.getIntegerInstance(Locale.US)
    val max = maxOf(goal.toLong(), days.maxOf { it.second }).coerceAtLeast(1)
    val spoken = "Steps, last 7 days: " + days.joinToString {
        "${it.first.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)} ${number.format(it.second)}"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetHeading("Steps")
        Text(
            "${number.format(days.sumOf { it.second } / days.size)} a day on average. Goal ${number.format(goal)}.",
            style = PosterType.detail, color = c.onSheetVariant,
        )
        Canvas(Modifier.fillMaxWidth().height(80.dp).semantics { contentDescription = spoken }) {
            val gap = 8.dp.toPx()
            val width = (size.width - gap * (days.size - 1)) / days.size
            days.forEachIndexed { i, (_, n) ->
                val h = (size.height * n / max).coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    if (n >= goal) c.selected else c.muted,
                    Offset(i * (width + gap), size.height - h), Size(width, h), CornerRadius(6.dp.toPx()),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { (d, _) ->
                Text(
                    d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.US), Modifier.weight(1f),
                    style = PosterType.caption, color = c.onSheetVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/** Every exercise by muscle group; a group opens on tap so the page stays short. */
@Composable
private fun Library(onExercise: (String) -> Unit) {
    val c = PosterTheme.colors
    val groups = remember { library() }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Column {
        SheetHeading("Exercise library", Modifier.padding(bottom = 6.dp))
        groups.forEach { group ->
            val expanded = open == group.label
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable(onClickLabel = if (expanded) "Hide" else "Show") { open = if (expanded) null else group.label }
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DayTile(group.kind, DayState.DONE, Modifier.size(44.dp), 44.dp, description = null)
                Text(group.label, Modifier.weight(1f), style = PosterType.strong)
                Text("${group.exercises.size}", style = PosterType.row, color = c.onSheetVariant)
            }
            if (expanded) {
                group.exercises.forEach { (id, name) ->
                    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "How to do it") { onExercise(id) }) {
                        Text(name, Modifier.padding(start = 58.dp, top = 14.dp, bottom = 14.dp), style = PosterType.row)
                        HorizontalDivider(color = c.line)
                    }
                }
            }
        }
    }
}

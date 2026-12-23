package com.akash.agni.ui.you

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.GoalType
import com.akash.agni.data.Measurement
import com.akash.agni.data.Reward
import com.akash.agni.data.length
import com.akash.agni.data.weight
import com.akash.agni.domain.RewardProgress
import com.akash.agni.domain.WeeklyReview
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.DayState
import com.akash.agni.ui.poster.DayTile
import com.akash.agni.ui.poster.ListRow
import com.akash.agni.ui.poster.MeterBar
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterNavBar
import com.akash.agni.ui.poster.PosterNumber
import com.akash.agni.ui.poster.PosterPage
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterTitle
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import com.akash.agni.ui.poster.SegmentedTabs
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Keeps the reward that is being edited over a rotation or a restart of the app. */
internal val RewardSaver: Saver<Reward?, Any> = listSaver(
    save = { r ->
        if (r == null) emptyList() else listOf(r.id, r.title, r.goalType.name, r.target, r.createdDay, r.unlockedDay ?: -1L)
    },
    restore = {
        Reward(
            it[0] as Long, it[1] as String, GoalType.valueOf(it[2] as String), it[3] as Double, it[4] as Long,
            (it[5] as Long).takeIf { day -> day >= 0 },
        )
    },
)

/** What the You screen can ask for. */
data class YouCallbacks(
    val onTab: (PosterTab) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onTips: () -> Unit = {},
    val onReview: () -> Unit = {},
    val onCheckIn: () -> Unit = {},
    val onDeleteCheckIn: (Measurement) -> Unit = {},
    val onReward: (Reward) -> Unit = {},
    val onAddReward: () -> Unit = {},
    val onJournal: (LocalDate, String, Int, Double?) -> Unit = { _, _, _, _ -> },
)

@Composable
fun YouTab(nav: AppNav) {
    val context = LocalContext.current
    val c = context.container
    val vm: YouViewModel = viewModel {
        YouViewModel(c, context.applicationContext.getSharedPreferences("week_review", Context.MODE_PRIVATE))
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val seen by vm.reviewSeen.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    var reviewing by rememberSaveable { mutableStateOf(false) }
    var checking by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable(stateSaver = RewardSaver) { mutableStateOf<Reward?>(null) }
    var deleting by remember { mutableStateOf<Measurement?>(null) }
    val s = state

    // Once on a Monday, when there is something to look back on.
    LaunchedEffect(s?.today, s?.review != null) {
        if (s?.review != null && WeeklyReview.opensByItself(s.today, seen)) {
            reviewing = true
            vm.seeReview(s.today)
        }
    }

    PosterTheme(DayKind.REST, LocalDark.current) {
        YouContent(
            s,
            YouCallbacks(
                onTab = nav::tab,
                onSettings = nav::settings,
                onTips = nav::tips,
                onReview = { reviewing = true },
                onCheckIn = { checking = true },
                onDeleteCheckIn = { deleting = it },
                onReward = { editing = it },
                onAddReward = {
                    editing = Reward(title = "", goalType = GoalType.WAIST_DOWN_IN, target = 1.0, createdDay = LocalDate.now().toEpochDay())
                },
                onJournal = { day, text, energy, sleep -> vm.saveJournal(day, text, energy, sleep) },
            ),
        )
        if (s == null) return@PosterTheme

        if (reviewing) ReviewSheet(s.review, onDismiss = { reviewing = false })
        if (checking) {
            CheckInDialog(
                history = s.measurements,
                initialWeightUnit = s.settings.weightUnit,
                initialLengthUnit = s.settings.lengthUnit,
                onConfirm = { w, waist, hips, thigh, wu, lu ->
                    vm.log(w, waist, hips, thigh)
                    if (wu != s.settings.weightUnit || lu != s.settings.lengthUnit) vm.setUnits(wu, lu)
                    checking = false
                },
                onDismiss = { checking = false },
            )
        }
        editing?.let { r ->
            RewardDialog(
                reward = r,
                st = s.settings,
                onSave = { vm.save(it); editing = null },
                onDelete = if (r.id != 0L) ({ vm.delete(r); editing = null }) else null,
                onDismiss = { editing = null },
            )
        }
        deleting?.let { m ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Delete this check-in?") },
                text = { Text("${dateLabel(m.day)}: ${checkInSummary(s, m)}. This can't be undone.") },
                confirmButton = { TextButton(onClick = { vm.delete(m); deleting = null }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            )
        }
    }
}

private fun checkInSummary(s: YouState, m: Measurement) = listOfNotNull(
    m.weightKg?.let { s.settings.weight(it) },
    m.waistIn?.let { "waist ${s.settings.length(it)}" },
    m.hipsIn?.let { "hips ${s.settings.length(it)}" },
    m.thighIn?.let { "thigh ${s.settings.length(it)}" },
).joinToString(" · ")

/** The You screen without data loading. */
@Composable
fun YouContent(state: YouState?, callbacks: YouCallbacks) {
    val c = PosterTheme.colors
    var monthsBack by rememberSaveable { mutableStateOf(0) }
    val month = state?.let { YearMonth.from(it.today).minusMonths(monthsBack.toLong()) }
    PosterPage(
        header = {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
                Box(Modifier.weight(1f)) {
                    if (state != null && month != null) {
                        PosterTitle(monthTitle(state.workoutsIn(month), month, state.today), size = 48.sp, lineHeight = .9f)
                    }
                }
                RoundIconButton(PosterIcons.Gear, "Settings", callbacks.onSettings)
            }
        },
        bottomBar = { PosterNavBar(PosterTab.YOU, callbacks.onTab) },
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        contentArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state == null || month == null) return@PosterPage
        Month(state, month, onMonth = { monthsBack = (monthsBack + it).coerceAtLeast(0) })
        if (state.lifts.isNotEmpty()) Strength(state.lifts)
        Body(state, callbacks)
        Column {
            ListRow("Your last week", null, onClick = callbacks.onReview)
            ListRow("Coach tips", null, onClick = callbacks.onTips)
        }
        JournalCard(state.today, state.journal, callbacks.onJournal)
        state.notes.forEach { note ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(dateLabel(note.day), style = PosterType.label, color = c.onSheetVariant)
                Text(note.text, style = PosterType.detail)
            }
        }
        Weight(state)
        CheckIns(state, callbacks)
        Progress(state)
        Treat(state)
        Rewards(state, callbacks)
    }
}

@Composable
private fun Month(state: YouState, month: YearMonth, onMonth: (Int) -> Unit) {
    val c = PosterTheme.colors
    val cells = remember(state.today, state.startDay, month, state.info) {
        monthGrid(month, state.today, state.startDay, state.info)
    }
    val earliest = YearMonth.from(minOf(state.startDay, state.workoutDays.minOrNull()?.let(LocalDate::ofEpochDay) ?: state.startDay))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), style = PosterType.caption, color = c.onSheetVariant, textAlign = TextAlign.Center)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { t ->
                    val cell = Modifier.weight(1f)
                    if (t == null) {
                        Box(cell.height(32.dp))
                    } else if (t.state == TileState.BEFORE) {
                        Box(cell.height(32.dp).semantics { contentDescription = t.spoken }, contentAlignment = Alignment.Center) {
                            Text("${t.date.dayOfMonth}", style = PosterType.caption, color = c.onSheetVariant)
                        }
                    } else {
                        val look = when (t.state) {
                            TileState.DONE -> DayState.DONE
                            TileState.TODAY -> DayState.TODAY
                            TileState.OPEN -> DayState.MISSED
                            else -> DayState.UPCOMING
                        }
                        DayTile(t.kind, look, cell, 32.dp, description = t.spoken)
                    }
                }
            }
        }
        if (month > earliest || month < YearMonth.from(state.today)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (month > earliest) RoundIconButton(PosterIcons.Back, "Month before", { onMonth(1) })
                Text(
                    monthName(month, state.today), Modifier.weight(1f), style = PosterType.label,
                    color = c.onSheetVariant, textAlign = TextAlign.Center,
                )
                if (month < YearMonth.from(state.today)) {
                    RoundIconButton(PosterIcons.Back, "Month after", { onMonth(-1) }, Modifier.rotate(180f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Strength(lifts: List<Lift>) {
    val c = PosterTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetHeading("Getting stronger")
        lifts.forEach { lift ->
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(lift.name, style = PosterType.text(17.sp, 600, 1.2f))
                    Text(lift.text, style = PosterType.text(16.sp, 600, 1.2f))
                }
                // The first part is your first time, the yellow part what you added since. The numbers say it too.
                Box(Modifier.clearAndSetSemantics {}) {
                    MeterBar(lift.now, "", height = 10.dp, fill = PosterColors.Genda)
                    MeterBar(minOf(lift.then, lift.now), "", height = 10.dp, track = androidx.compose.ui.graphics.Color.Transparent, fill = if (c.dark) PosterColors.Lilac else c.selected)
                }
            }
        }
    }
}

@Composable
private fun Body(state: YouState, callbacks: YouCallbacks) {
    val s = state.settings
    fun values(pick: (Measurement) -> Double?) = state.measurements.mapNotNull { m -> pick(m)?.let { m.day to it } }
    val tiles = listOfNotNull(
        measure("Weight", values { it.weightKg }, s::weight),
        measure("Waist", values { it.waistIn }, s::length),
        measure("Hips", values { it.hipsIn }, s::length),
        measure("Thigh", values { it.thighIn }, s::length),
    )
    // Three in a row, then the reward, so that both are on the first screen. Large text gets two.
    val rows = tiles.chunked(if (LocalDensity.current.fontScale > 1.15f) 2 else 3)
    val columns = if (LocalDensity.current.fontScale > 1.15f) 2 else 3
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.firstOrNull()?.let { MeasureRow(it, columns) }
        NextReward(state, callbacks)
        rows.drop(1).forEach { MeasureRow(it, columns) }
        if (tiles.isEmpty()) {
            Text(
                "Check in once a week, at the same time of day. The trend says more than any single day.",
                style = PosterType.detail, color = PosterTheme.colors.onSheetVariant,
            )
        }
        PillButton("Check in", callbacks.onCheckIn, Modifier.fillMaxWidth())
    }
}

@Composable
private fun MeasureRow(tiles: List<Measure>, columns: Int) {
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { tile ->
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .background(PosterTheme.colors.mist, RoundedCornerShape(20.dp))
                    .padding(10.dp)
                    .semantics(mergeDescendants = true) {},
            ) {
                PosterNumber(tile.value, 28.sp)
                Text(tile.detail, color = PosterTheme.colors.onSheetVariant, style = PosterType.text(13.sp, 500, 1.2f))
            }
        }
        repeat(columns - tiles.size) { Box(Modifier.weight(1f)) }
    }
}

/** The reward you are closest to. */
@Composable
private fun NextReward(state: YouState, callbacks: YouCallbacks) {
    val c = PosterTheme.colors
    val next = state.snapshot.rewards.filter { it.reward.unlockedDay == null }.maxByOrNull { it.fraction } ?: return
    val r = next.reward
    val name = rewardName(r.title)
    val percent = (next.fraction * 100).roundToInt()
    SheetCard(Modifier.fillMaxWidth(), color = c.accent, contentColor = c.onAccent, onClick = { callbacks.onReward(r) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("${toGo(r.goalType, next.current, r.target, state.settings::goalAmount)} unlocks:", style = PosterType.text(17.sp, 600, 1.25f))
                Text(name ?: "Name your reward", style = PosterType.text(17.sp, 600, 1.25f))
            }
            PosterNumber("$percent%", 40.sp)
        }
    }
}

@Composable
private fun Weight(state: YouState) {
    val c = PosterTheme.colors
    var period by rememberSaveable { mutableStateOf(Period.M3) }
    val weighIns = state.measurements.mapNotNull { m -> m.weightKg?.let { m.day to it } }
    if (weighIns.isEmpty()) return
    val points = weightSeries(weighIns, state.today.toEpochDay(), period)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetHeading("Weight trend")
        SegmentedTabs(Period.entries.map { it.label }, period.ordinal, onSelect = { period = Period.entries[it] })
        if (points.isEmpty()) {
            Text("No weigh-in in these ${period.label}.", style = PosterType.detail, color = c.onSheetVariant)
        } else {
            WeightChart(points, state.settings::weight)
            Text(
                "Line: 14-day average, now ${state.settings.weight(points.last().average)}. Dots: your weigh-ins.",
                style = PosterType.label, color = c.onSheetVariant,
            )
        }
    }
}

private const val FIRST_CHECK_INS = 3

/** Recent check-ins, so that a wrong one can be removed. */
@Composable
private fun CheckIns(state: YouState, callbacks: YouCallbacks) {
    val c = PosterTheme.colors
    var all by rememberSaveable { mutableStateOf(false) }
    val ms = state.measurements
    if (ms.isEmpty()) return
    Column {
        SheetHeading("Check-ins")
        (if (all) ms else ms.takeLast(FIRST_CHECK_INS)).asReversed().forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(dateLabel(m.day), style = PosterType.label, color = c.onSheetVariant)
                    Text(checkInSummary(state, m), style = PosterType.detail)
                }
                TextButton(
                    onClick = { callbacks.onDeleteCheckIn(m) },
                    modifier = Modifier.semantics { contentDescription = "Delete check-in of ${dateLabel(m.day)}" },
                ) { Text("Delete") }
            }
        }
        if (ms.size > FIRST_CHECK_INS) {
            TextButton(onClick = { all = !all }) { Text(if (all) "Show fewer" else "Show all ${ms.size}") }
        }
    }
}

/** Level, XP and streak. */
@Composable
private fun Progress(state: YouState) {
    val c = PosterTheme.colors
    val number = NumberFormat.getIntegerInstance(Locale.US)
    val level = state.snapshot.level
    val streak = state.snapshot.streak
    val freezes = state.snapshot.freezes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetHeading("Level ${level.level}: ${level.name}")
        MeterBar(level.progress, "Level ${level.level}, ${number.format(level.toNext)} XP to the next level")
        Text(
            "${number.format(level.totalXp)} XP. ${number.format(level.toNext)} XP to level ${level.level + 1}.",
            style = PosterType.detail, color = c.onSheetVariant,
        )
        Text(
            "$streak day streak, $freezes ${if (freezes == 1) "freeze" else "freezes"}",
            Modifier.padding(top = 6.dp), style = PosterType.strong,
        )
        Text(
            "A freeze covers a missed day. You earn one every 7 days on track, up to 3.",
            style = PosterType.detail, color = c.onSheetVariant,
        )
    }
}

/** The weekly calorie bank toward the treat. */
@Composable
private fun Treat(state: YouState) {
    val c = PosterTheme.colors
    val number = NumberFormat.getIntegerInstance(Locale.US)
    val bank = state.snapshot.bank
    val treat = state.settings.treatName
    val goal = state.settings.treatKcal
    val line = when {
        bank < 0 -> "This week is ${number.format(abs(bank))} kcal over the target so far."
        bank >= goal -> "$treat fits this week. Enjoy it."
        else -> "${number.format(bank)} of ${number.format(goal)} kcal saved this week."
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetHeading(treat)
        MeterBar(state.snapshot.treatProgress, line, fill = PosterColors.Genda)
        Text(line, style = PosterType.row)
        Text(
            "Only days with a full food log count, at most 200 kcal each. It starts again on Monday.",
            style = PosterType.detail, color = c.onSheetVariant,
        )
    }
}

@Composable
private fun Rewards(state: YouState, callbacks: YouCallbacks) {
    val c = PosterTheme.colors
    val rewards = state.snapshot.rewards
    Column {
        SheetHeading("Your rewards")
        if (rewards.isEmpty()) {
            Text(
                "Name something you want, and the goal that earns it.",
                Modifier.padding(top = 6.dp), style = PosterType.detail, color = c.onSheetVariant,
            )
        }
        rewards.forEach { RewardRow(state, it, onClick = { callbacks.onReward(it.reward) }) }
        PillButton("Add a reward", callbacks.onAddReward, Modifier.fillMaxWidth().padding(top = 10.dp), PillStyle.Mist)
    }
}

@Composable
private fun RewardRow(state: YouState, progress: RewardProgress, onClick: () -> Unit) {
    val r = progress.reward
    val amount = state.settings::goalAmount
    val status = if (r.unlockedDay != null) "Unlocked" else "${(progress.fraction * 100).roundToInt()}%"
    ListRow(
        "${rewardName(r.title) ?: "Name your reward"}\n${goalLine(r.goalType, r.target, amount)}",
        status,
        onClick = onClick,
    )
}

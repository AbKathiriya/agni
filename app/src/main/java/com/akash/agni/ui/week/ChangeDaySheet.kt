package com.akash.agni.ui.week

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetHeading
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val activityIdeas = listOf("Badminton", "Cricket", "Walk", "Swimming", "Hike", "Yoga", "Tennis")

/** "today", "tomorrow" or "Fri 25 Dec". */
fun dayWords(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.US))
}

/** What the sheet writes to the schedule. */
sealed interface DayChange {
    /** A plan workout, your own activity or rest (null), optionally pushing what was planned to the next day. */
    data class Set(val workout: Workout?, val move: Boolean) : DayChange
    data class Swap(val other: LocalDate) : DayChange
    data object Reset : DayChange
}

/**
 * Change what a day is: play a sport instead, do another workout, rest, or swap with another day. The rules are
 * in [com.akash.agni.domain.Schedule].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeDaySheet(date: LocalDate, onDismiss: () -> Unit) {
    val c = LocalContext.current.container
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val today by c.today.date.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val overrides = settings?.planOverrides ?: return

    PosterTheme(Plan.forDate(date, overrides)?.dayKind ?: DayKind.REST, LocalDark.current) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PosterTheme.colors.sheet,
            contentColor = PosterTheme.colors.onSheet,
        ) {
            ChangeDayContent(date, today, overrides, Modifier.verticalScroll(rememberScrollState())) { change ->
                scope.launch {
                    val next = date.plusDays(1)
                    when (change) {
                        is DayChange.Set ->
                            if (change.move) c.schedule.replaceAndMove(date, change.workout, next)
                            else c.schedule.set(date, change.workout)
                        is DayChange.Swap -> c.schedule.swap(date, change.other)
                        DayChange.Reset -> c.schedule.reset(date)
                    }
                    onDismiss()
                }
            }
        }
    }
}

/** The inside of [ChangeDaySheet]. [start] preselects a choice: a workout id, "activity" or "rest". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChangeDayContent(
    date: LocalDate,
    today: LocalDate,
    overrides: Map<Long, String>,
    modifier: Modifier = Modifier,
    start: String? = null,
    onChange: (DayChange) -> Unit,
) {
    val c = PosterTheme.colors
    val current = Plan.forDate(date, overrides)
    val next = date.plusDays(1)
    val nextPlan = Plan.forDate(next, overrides)
    var choice by rememberSaveable { mutableStateOf(start) }
    var name by rememberSaveable { mutableStateOf("Badminton") }
    // Only worth moving a strength day; a walk can simply be replaced.
    var move by rememberSaveable { mutableStateOf(current != null && !current.cardioOnly) }

    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeading("Change ${dayWords(date, today)}")
        Text("Planned: ${current?.title ?: "Rest"}", color = c.onSheetVariant, style = PosterType.detail)

        SheetHeading("Do something else")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PickChip("Sport or activity", choice == Plan.activity.id, { choice = Plan.activity.id })
            Plan.all.filter { it.id != Plan.activity.id && it.id != current?.id }.forEach { w ->
                PickChip(w.title, choice == w.id, { choice = w.id })
            }
            if (current != null) PickChip("Rest", choice == Plan.REST, { choice = Plan.REST })
        }

        if (choice == Plan.activity.id) {
            OutlinedTextField(
                name, { name = it.replace("\n", " ") },
                label = { Text("What are you doing?") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activityIdeas.forEach { idea -> PickChip(idea, name == idea, { name = idea }) }
            }
            Text(
                "It counts as the day's workout when it lasts 20 minutes or more. Track it on your watch, or log it on the Week tab.",
                color = c.onSheetVariant, style = PosterType.detail,
            )
        }

        val picked = choice
        if (picked != null) {
            if (current != null) {
                Row(
                    Modifier.fillMaxWidth().toggleable(move, role = Role.Checkbox) { move = it }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = move, onCheckedChange = null)
                    Text(
                        "Move ${current.title} to ${dayWords(next, today)}" + (nextPlan?.let { " (replaces ${it.title})" } ?: ""),
                        style = PosterType.row,
                    )
                }
            }
            PillButton(
                "Save",
                {
                    val workout = when (picked) {
                        Plan.REST -> null
                        Plan.activity.id -> Plan.activity.copy(title = name.trim().ifBlank { "Your activity" })
                        else -> Plan.byId[picked]
                    }
                    onChange(DayChange.Set(workout, move && current != null))
                },
                Modifier.fillMaxWidth(),
            )
        }

        SheetHeading("Or swap with another day")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (1L..6L).map { date.plusDays(it) }.forEach { other ->
                val title = Plan.forDate(other, overrides)?.title ?: "Rest"
                val day = dayWords(other, today).replaceFirstChar { it.uppercase() }
                PickChip("$day · $title", false, { onChange(DayChange.Swap(other)) })
            }
        }

        if (overrides.containsKey(date.toEpochDay())) {
            PillButton("Reset to the original plan", { onChange(DayChange.Reset) }, Modifier.fillMaxWidth(), PillStyle.Mist)
        }
    }
}

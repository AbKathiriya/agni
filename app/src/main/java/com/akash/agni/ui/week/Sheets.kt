package com.akash.agni.ui.week

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.akash.agni.data.Plan
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetHeading
import com.akash.agni.ui.poster.StartButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosterSheet(onDismiss: () -> Unit, content: @Composable (Modifier) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PosterTheme.colors.sheet,
        contentColor = PosterTheme.colors.onSheet,
    ) { content(Modifier.verticalScroll(rememberScrollState())) }
}

@Composable
fun DaySheet(
    day: DayRow,
    onDismiss: () -> Unit,
    onExercise: (String) -> Unit,
    onStart: () -> Unit,
    onChange: () -> Unit,
    onLog: () -> Unit,
) = PosterSheet(onDismiss) { DayContent(day, it, onExercise, onStart, onChange, onLog) }

/** One day: its exercises with the sets and reps of this plan week. */
@Composable
fun DayContent(
    day: DayRow,
    modifier: Modifier = Modifier,
    onExercise: (String) -> Unit = {},
    onStart: () -> Unit = {},
    onChange: () -> Unit = {},
    onLog: () -> Unit = {},
) {
    val c = PosterTheme.colors
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            SheetHeading(day.title)
            Text(day.done ?: day.detail, style = PosterType.detail, color = c.onSheetVariant)
        }
        val workout = day.workout
        if (workout != null && workout.id != Plan.activity.id) {
            Column {
                workout.blocks.forEach { b ->
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(onClickLabel = "How to do it") { onExercise(b.exerciseId) }
                            .semantics(mergeDescendants = true) {},
                    ) {
                        Column(Modifier.padding(vertical = 10.dp)) {
                            Text(b.exercise.name, style = PosterType.row)
                            Text(
                                prescriptionLine(b.kind, b.sets, b.repsMin, b.repsMax, b.seconds, b.perSide),
                                style = PosterType.label, color = c.onSheetVariant,
                            )
                        }
                        HorizontalDivider(color = c.line)
                    }
                }
            }
        }
        if (day.canStart && day.done == null) StartButton("Start", onStart, Modifier.fillMaxWidth())
        if (day.isToday && day.planned?.id == Plan.activity.id) PillButton("Log it", onLog, Modifier.fillMaxWidth())
        PillButton("Change this day", onChange, Modifier.fillMaxWidth(), PillStyle.Mist)
    }
}

@Composable
fun WorkoutSheet(item: HistoryItem, onDismiss: () -> Unit, onDelete: () -> Unit) =
    PosterSheet(onDismiss) { WorkoutContent(item, it, onDelete) }

/** A finished workout: what was measured, every set, and delete. */
@Composable
fun WorkoutContent(item: HistoryItem, modifier: Modifier = Modifier, onDelete: () -> Unit = {}) {
    val c = PosterTheme.colors
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            SheetHeading(item.title)
            Text(item.summary, style = PosterType.detail, color = c.onSheetVariant)
            if (item.stats.isNotEmpty()) Text(item.stats, style = PosterType.detail, color = c.onSheetVariant)
            Text(item.source, style = PosterType.detail, color = c.onSheetVariant)
        }
        item.sets.forEach { group ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(group.name, style = PosterType.strong)
                group.lines.forEach { Text(it, style = PosterType.detail) }
            }
        }
        PillButton("Delete workout", onDelete, Modifier.fillMaxWidth(), PillStyle.Mist)
    }
}

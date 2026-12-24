package com.akash.agni.ui.you

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.akash.agni.ui.poster.ListRow
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetCard
import com.akash.agni.ui.poster.SheetHeading
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(review: ReviewText?, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PosterTheme.colors.sheet,
        contentColor = PosterTheme.colors.onSheet,
    ) { ReviewContent(review, Modifier.verticalScroll(rememberScrollState()), onDismiss) }
}

/** Last week in numbers and one thing to do next. */
@Composable
fun ReviewContent(text: ReviewText?, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    val c = PosterTheme.colors
    val number = NumberFormat.getIntegerInstance(Locale.US)
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeading("Your last week")
        if (text == null) {
            Text(
                "Nothing was logged last week. The review shows up after a week with food or workouts in it.",
                style = PosterType.detail, color = c.onSheetVariant,
            )
        } else {
            val r = text.review
            Text("${dateLabel(r.from.toEpochDay())} to ${dateLabel(r.to.toEpochDay())}", style = PosterType.detail, color = c.onSheetVariant)
            SheetCard(Modifier.fillMaxWidth(), color = PosterColors.Genda, contentColor = PosterColors.Ink) {
                Text("For this week", style = PosterType.label)
                Text(r.action.title, style = PosterType.text(PosterType.heading.fontSize, 700, 1.2f))
                Text(r.action.detail, style = PosterType.detail)
            }
            Column {
                r.avgKcal?.let { ListRow("Average intake", "${number.format(it)} kcal") }
                ListRow("Target", "${number.format(r.avgTarget)} kcal")
                ListRow("Days with a full food log", "${r.completeDays} of ${r.days}")
                ListRow("Protein goal met", "${r.proteinDays} of ${r.days} days")
                ListRow("Workouts done", "${r.workoutsDone} of ${r.workoutsPlanned} planned")
                ListRow("Strength sessions", "${r.strengthDone} of ${r.strengthPlanned}")
            }
            text.weightTrend?.let { Text(it, style = PosterType.row) }
            text.waist?.let { Text(it, style = PosterType.row) }
            text.bestLift?.let { Text("Best lift: $it.", style = PosterType.row) }
        }
        PillButton("Done", onDone, Modifier.fillMaxWidth())
    }
}

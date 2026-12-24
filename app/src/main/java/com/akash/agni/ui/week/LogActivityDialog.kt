package com.akash.agni.ui.week

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akash.agni.container
import com.akash.agni.ui.poster.PosterIcons
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.RoundIconButton
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

private data class Intensity(val label: String, val met: Double, val examples: String)

private val intensities = listOf(
    Intensity("Light", 3.5, "easy yoga, casual walk"),
    Intensity("Moderate", 5.5, "social badminton, doubles tennis, hike"),
    Intensity("Hard", 7.5, "competitive badminton, singles, swimming laps"),
)

/**
 * Log a sport or activity you did not track on the watch, for today or an earlier day. Calories are an estimate
 * from intensity, weight and time.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogActivityDialog(initialName: String, weightKg: Double, onDismiss: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val today = c.today.now()
    var back by rememberSaveable { mutableLongStateOf(0L) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var minutes by rememberSaveable { mutableStateOf("60") }
    var level by rememberSaveable { mutableIntStateOf(1) }
    val intensity = intensities[level]
    var saving by remember { mutableStateOf(false) }
    val date: LocalDate = today.minusDays(back)
    val mins = minutes.toIntOrNull() ?: 0
    val kcal = ((intensity.met - 1) * weightKg * mins / 60).roundToInt()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log an activity") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(PosterIcons.Minus, "The day before", { back++ })
                    Text(
                        dayWords(date, today).replaceFirstChar { it.uppercase() },
                        Modifier.weight(1f), textAlign = TextAlign.Center, style = PosterType.strong,
                    )
                    RoundIconButton(PosterIcons.Plus, "The day after", { if (back > 0) back-- })
                }
                OutlinedTextField(name, { name = it }, label = { Text("Activity") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    minutes, { v -> minutes = v.filter { it.isDigit() }.take(4) },
                    label = { Text("Duration") }, suffix = { Text("min") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    intensities.forEachIndexed { i, it -> PickChip(it.label, i == level, { level = i }) }
                }
                Text("For example ${intensity.examples}.", color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
                Text("About $kcal kcal", style = PosterType.strong)
                Text(
                    "It counts as the day's workout at 20 minutes or more, on a walk, activity or rest day.",
                    color = PosterTheme.colors.onSheetVariant, style = PosterType.detail,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = mins > 0 && name.isNotBlank() && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        c.importer.logManual(date, name.trim(), mins, kcal.toDouble())
                        onDismiss()
                    }
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

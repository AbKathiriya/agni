package com.akash.agni.ui.you

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.oneDp
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetHeading
import com.akash.agni.ui.week.PickChip
import java.time.LocalDate

private val energies = listOf("Low", "Meh", "Okay", "Good", "Great")

/** Hours of sleep as typed; null for empty or impossible. */
fun parseSleep(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..24.0 }

/** The hours to store: what was typed, nothing for an empty field, and the saved value for one that is no time. */
fun sleepToSave(text: String, saved: Double?): Double? = if (text.isBlank()) null else parseSleep(text) ?: saved

/**
 * Today's energy, sleep and note. It saves by itself: when a field is left, when energy is picked, and when you
 * leave the screen. [onSave] is only called when something differs from [entry].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalCard(day: LocalDate, entry: JournalEntry?, onSave: (LocalDate, String, Int, Double?) -> Unit) {
    val c = PosterTheme.colors
    var text by remember(day, entry) { mutableStateOf(entry?.text.orEmpty()) }
    var energy by remember(day, entry) { mutableIntStateOf(entry?.energy ?: 0) }
    var sleep by remember(day, entry) { mutableStateOf(entry?.sleepHours?.oneDp().orEmpty()) }

    // Stays after the saved value is back in the field, so that you see why it is.
    var refused by rememberSaveable(day) { mutableStateOf(false) }
    val wrong = sleep.isNotBlank() && parseSleep(sleep) == null

    val save by rememberUpdatedState {
        if (sleep.isNotBlank() && parseSleep(sleep) == null) refused = true
        val hours = sleepToSave(sleep, entry?.sleepHours)
        val changed = text.trim() != entry?.text.orEmpty() || energy != (entry?.energy ?: 0) || hours != entry?.sleepHours
        if (changed) onSave(day, text.trim(), energy, hours)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { save() }
    androidx.compose.runtime.DisposableEffect(day) { onDispose { save() } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetHeading("Today's journal")
        Text("Sleep helps the coach decide how hard today should be.", style = PosterType.detail, color = c.onSheetVariant)
        Text("Energy", style = PosterType.label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            energies.forEachIndexed { i, label -> PickChip(label, energy == i + 1, { energy = i + 1; save() }, padding = 12.dp) }
        }
        OutlinedTextField(
            sleep, { v -> refused = false; sleep = v.filter { it.isDigit() || it == '.' || it == ',' } },
            label = { Text("Sleep last night") }, suffix = { Text("hours") }, singleLine = true,
            isError = wrong || refused,
            supportingText = if (wrong || refused) {
                { Text("Sleep is from 0 to 24 hours. The saved value stays.") }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) save() },
        )
        OutlinedTextField(
            text, { text = it }, label = { Text("Note") }, placeholder = { Text("How did today go?") }, minLines = 3,
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) save() },
        )
    }
}

package com.akash.agni.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.data.Plan
import com.akash.agni.player.Phase
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.EmberButton
import com.akash.agni.ui.components.Muted
import com.akash.agni.ui.components.SectionLabel

/** Shown on Today while a workout is stored. Nothing otherwise. */
@Composable
fun ResumeCard(onResume: (workoutId: String) -> Unit) {
    val active = LocalContext.current.container.workout
    val session by active.session.collectAsStateWithLifecycle()
    val finished by active.finished.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    val s = session ?: return
    // A DONE session is being saved; offer it only if that failed.
    val failed = s.phase == Phase.DONE
    if (failed && finished?.failed != true) return

    AgniCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(if (failed) "Not saved yet" else "Workout in progress")
            Text(s.title, style = MaterialTheme.typography.headlineSmall)
            Muted("${s.setsDone} " + (if (s.setsDone == 1) "set" else "sets") + " done")
            if (failed) {
                EmberButton("Try to save again", active::retrySave)
            } else {
                EmberButton("Resume workout", { onResume(Plan.fromValue(s.planValue)?.id.orEmpty()) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = active::finish) { Text("Save what I did") }
                    TextButton(onClick = { confirmDiscard = true }) {
                        Text("Discard", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (confirmDiscard) DiscardDialog(s.setsDone, onDiscard = active::discard, onDismiss = { confirmDiscard = false })
}

@Composable
fun DiscardDialog(setsDone: Int, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Discard workout?") },
        text = {
            Text(
                if (setsDone == 0) "Nothing has been logged yet."
                else "This deletes the " + (if (setsDone == 1) "set" else "$setsDone sets") + " you did. You can't undo it."
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onDiscard() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep it") } },
    )
}

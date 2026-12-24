package com.akash.agni.workout

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** Asked before a workout is thrown away. */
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

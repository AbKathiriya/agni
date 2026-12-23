package com.akash.agni.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.backup.AutoBackup
import com.akash.agni.backup.AutoBackupState
import com.akash.agni.backup.BackupRules
import com.akash.agni.container
import com.akash.agni.data.Backup
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.Muted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Lives outside the screen: work goes on if the user leaves, and the result is there when they return. */
private object BackupTask {
    data class Pending(val uri: Uri, val info: Backup.Info, val undo: Boolean)
    data class State(
        val busy: Boolean = false,
        val message: String? = null,
        val failed: Boolean = false,
        val pending: Pending? = null,
    )

    val state = MutableStateFlow(State())
}

/** Export, restore and undo for all of the user's data. */
@Composable
fun BackupCard() {
    val context = LocalContext.current.applicationContext
    val c = context.container
    val backup = remember { Backup(context, c.db, c.settings) { c.wear.pushToday() } }
    val state by BackupTask.state.collectAsStateWithLifecycle()
    val lastExport by c.settings.lastExportDay.collectAsStateWithLifecycle(initialValue = null)
    val canUndo = remember(state) { backup.safetyCopy.exists() }

    /** Runs [work] on the app scope; it returns the next state. */
    fun run(failure: String, work: suspend () -> BackupTask.State) {
        BackupTask.state.value = BackupTask.State(busy = true)
        c.scope.launch {
            BackupTask.state.value = try {
                work()
            } catch (e: Backup.Refused) {
                BackupTask.State(message = e.message, failed = true)
            } catch (e: Exception) {
                BackupTask.State(message = failure, failed = true)
            }
        }
    }

    fun check(uri: Uri, undo: Boolean) = run("Could not read the file. Nothing changed.") {
        val info = open(context, uri).use { backup.inspect(it) }
        if (info.canRestore) BackupTask.State(pending = BackupTask.Pending(uri, info, undo))
        else BackupTask.State(message = info.problem, failed = true)
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) run("Could not save the export. Try another folder.") {
            val summary = try {
                // "wt" empties a file that is being written over.
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { backup.export(it) }
            } catch (e: Exception) {
                // Half a file must not look like an export.
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                throw e
            }
            c.settings.setLastExportDay(LocalDate.now().toEpochDay())
            BackupTask.State(message = "Saved ${describe(summary)}.")
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) check(uri, undo = false)
    }

    AgniCard {
        Text("Your data", style = MaterialTheme.typography.titleMedium)
        Muted("Save everything in one file, and bring it back later. The file is not locked, so keep it somewhere private.")
        Muted(
            lastExport?.let { "Last export: ${day(LocalDate.ofEpochDay(it))}" } ?: "You have no export yet",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = { exporter.launch("agni-${LocalDate.now()}.json") }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Export")
        }
        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Restore")
        }
        if (canUndo) {
            TextButton(onClick = { check(Uri.fromFile(backup.safetyCopy), undo = true) }, enabled = !state.busy) {
                Text("Undo restore")
            }
        }
        if (state.busy) Muted("Working…")
        state.message?.let {
            Text(
                it, style = MaterialTheme.typography.bodyMedium,
                color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        HorizontalDivider()
        WeeklyBackup(remember { AutoBackup(context, c.settings, backup) }, restoring = state.busy)
    }

    state.pending?.let { pending ->
        val dismiss = { BackupTask.state.value = BackupTask.State() }
        val summary = checkNotNull(pending.info.summary)
        val date = pending.info.exportedAt?.let { day(it.atZone(ZoneId.systemDefault()).toLocalDate()) }
        val what = if (pending.undo) "Your data before the last restore" else "Export of ${date ?: "an unknown date"}"
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(if (pending.undo) "Undo restore?" else "Restore?") },
            text = { Text("$what: ${describe(summary)}. This replaces everything in the app now.") },
            confirmButton = {
                TextButton(onClick = {
                    run("Could not restore. Your data did not change.") {
                        val done = open(context, pending.uri).use { backup.restore(it) }
                        BackupTask.State(message = "Restored ${describe(done)}.")
                    }
                }) { Text("Replace my data") }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        )
    }
}

/** The weekly copy into a folder he picks. */
@Composable
private fun WeeklyBackup(auto: AutoBackup, restoring: Boolean) {
    val c = LocalContext.current.applicationContext.container
    val state by c.settings.autoBackup.collectAsStateWithLifecycle(initialValue = AutoBackupState())
    val running by AutoBackup.running.collectAsStateWithLifecycle()
    val busy = running || restoring

    // Puts the weekly job back if it got lost. An existing one is left as it is.
    LaunchedEffect(state.on) { if (state.on && state.folder != null) auto.schedule() }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) c.scope.launch {
            // A provider that won't keep the permission can't be used; the switch stays as it was.
            if (runCatching { auto.choose(uri) }.isSuccess) auto.run()
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Back up each week", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = state.on,
            enabled = !busy,
            onCheckedChange = { on ->
                if (on && state.folder == null) folderPicker.launch(null) else c.scope.launch { auto.setOn(on) }
            },
        )
    }
    Muted(
        "Keeps the newest ${BackupRules.KEEP} files in a folder you pick. Google Drive usually can't be picked here, " +
            "and a folder on this phone is lost with the phone, so export to Drive now and then.",
        style = MaterialTheme.typography.bodySmall,
    )
    if (state.folder == null) return
    Muted("Folder: ${state.folderName ?: "chosen folder"}", style = MaterialTheme.typography.bodySmall)
    Muted(
        state.lastDay?.let { "Last backup: ${day(LocalDate.ofEpochDay(it))}" } ?: "No backup yet",
        style = MaterialTheme.typography.bodySmall,
    )
    state.error?.let {
        Text(BackupRules.failureText(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    OutlinedButton(onClick = { c.scope.launch { auto.run() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (running) "Backing up…" else "Back up now")
    }
    TextButton(onClick = { folderPicker.launch(null) }, enabled = !busy) { Text("Change folder") }
}

private fun open(context: Context, uri: Uri) = checkNotNull(context.contentResolver.openInputStream(uri))

private fun describe(s: Backup.Summary): String {
    fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
    return listOf(
        count(s.foodEntries, "food entry", "food entries"),
        count(s.workouts, "workout", "workouts"),
        count(s.weighIns, "weigh-in", "weigh-ins"),
    ).joinToString()
}

/** "20 December", with the year when it is not this one. */
private fun day(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern(if (date.year == LocalDate.now().year) "d MMMM" else "d MMMM yyyy"))

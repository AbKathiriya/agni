package com.akash.agni.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.backup.AutoBackup
import com.akash.agni.backup.AutoBackupState
import com.akash.agni.backup.BackupRules
import com.akash.agni.container
import com.akash.agni.data.Backup
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetCard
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

/** What "Your data" shows about the export, the restore and the weekly backup. */
data class BackupUi(
    val lastExport: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val failed: Boolean = false,
    val canUndo: Boolean = false,
    val weekly: AutoBackupState = AutoBackupState(),
    val running: Boolean = false,
)

class BackupActions(
    val export: () -> Unit = {},
    val restore: () -> Unit = {},
    val undo: () -> Unit = {},
    val setWeekly: (Boolean) -> Unit = {},
    val backUpNow: () -> Unit = {},
    val pickFolder: () -> Unit = {},
)

/** Export, restore, undo and the weekly copy of all of the user's data. */
@Composable
fun BackupCard() {
    val context = LocalContext.current.applicationContext
    val c = context.container
    val backup = remember { Backup(context, c.db, c.settings) {
            // Neither the phone nor the file may have had a plan start: pin it now, not at the next launch.
            c.settings.ensurePlanStart()
            c.wear.pushToday()
        } }
    val auto = remember { AutoBackup(context, c.settings, backup) }
    val state by BackupTask.state.collectAsStateWithLifecycle()
    val lastExport by c.settings.lastExportDay.collectAsStateWithLifecycle(initialValue = null)
    val weekly by c.settings.autoBackup.collectAsStateWithLifecycle(initialValue = AutoBackupState())
    val running by AutoBackup.running.collectAsStateWithLifecycle()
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
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) c.scope.launch {
            // A provider that won't keep the permission can't be used; the switch stays as it was.
            if (runCatching { auto.choose(uri) }.isSuccess) auto.run()
        }
    }
    // Puts the weekly job back if it got lost. An existing one is left as it is.
    LaunchedEffect(weekly.on) { if (weekly.on && weekly.folder != null) auto.schedule() }

    BackupContent(
        BackupUi(
            lastExport = lastExport?.let { day(LocalDate.ofEpochDay(it)) },
            busy = state.busy, message = state.message, failed = state.failed,
            canUndo = canUndo, weekly = weekly, running = running,
        ),
        BackupActions(
            export = { exporter.launch("agni-${LocalDate.now()}.json") },
            restore = { picker.launch(arrayOf("*/*")) },
            undo = { check(Uri.fromFile(backup.safetyCopy), undo = true) },
            setWeekly = { on ->
                if (on && weekly.folder == null) folderPicker.launch(null) else c.scope.launch { auto.setOn(on) }
            },
            backUpNow = { c.scope.launch { auto.run() } },
            pickFolder = { folderPicker.launch(null) },
        ),
    )

    state.pending?.let { pending ->
        val dismiss = { BackupTask.state.value = BackupTask.State() }
        val summary = checkNotNull(pending.info.summary)
        val date = pending.info.exportedAt?.let { day(it.atZone(ZoneId.systemDefault()).toLocalDate()) }
        val what = if (pending.undo) "Your data before the last restore" else "Export of ${date ?: "an unknown date"}"
        RestoreDialog(
            title = if (pending.undo) "Undo restore?" else "Restore?",
            text = "$what: ${describe(summary)}. This replaces everything in the app now.",
            onConfirm = {
                run("Could not restore. Your data did not change.") {
                    val done = open(context, pending.uri).use { backup.restore(it) }
                    BackupTask.State(message = "Restored ${describe(done)}.")
                }
            },
            onDismiss = dismiss,
        )
    }
}

@Composable
fun RestoreDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Replace my data") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun BackupContent(ui: BackupUi, actions: BackupActions, modifier: Modifier = Modifier) {
    val colors = PosterTheme.colors
    val busy = ui.busy || ui.running
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Quiet("Save everything in one file, and bring it back later. The file is not locked, so keep it somewhere private.")
        Quiet(ui.lastExport?.let { "Last export: $it" } ?: "You have no export yet.")
        PillButton("Export", actions.export, Modifier.fillMaxWidth(), enabled = !ui.busy)
        PillButton("Restore", actions.restore, Modifier.fillMaxWidth(), style = PillStyle.Mist, enabled = !ui.busy)
        if (ui.canUndo) {
            PillButton("Undo restore", actions.undo, Modifier.fillMaxWidth(), style = PillStyle.Mist, enabled = !ui.busy)
        }
        if (ui.busy) Quiet("Working…")
        ui.message?.let { Text(it, color = if (ui.failed) MaterialTheme.colorScheme.error else colors.onSheet, style = PosterType.detail) }

        Row(
            Modifier.fillMaxWidth().toggleable(ui.weekly.on, enabled = !busy, role = Role.Switch, onValueChange = actions.setWeekly)
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Back up each week", Modifier.weight(1f), style = PosterType.strong)
            Switch(checked = ui.weekly.on, onCheckedChange = null, enabled = !busy)
        }
        Quiet(
            "Keeps the newest ${BackupRules.KEEP} files in a folder you pick. Google Drive usually can't be picked here, " +
                "and a folder on this phone is lost with the phone, so export to Drive now and then.",
        )
        if (ui.weekly.folder != null) {
            SheetCard(Modifier.fillMaxWidth()) {
                Text("Folder: ${ui.weekly.folderName ?: "chosen folder"}", style = PosterType.strong)
                Quiet(ui.weekly.lastDay?.let { "Last backup: ${day(LocalDate.ofEpochDay(it))}" } ?: "No backup yet")
                ui.weekly.error?.let {
                    Text(BackupRules.failureText(it), color = MaterialTheme.colorScheme.error, style = PosterType.detail)
                }
            }
            PillButton(if (ui.running) "Backing up…" else "Back up now", actions.backUpNow, Modifier.fillMaxWidth(), style = PillStyle.Mist, enabled = !busy)
            PillButton("Change folder", actions.pickFolder, Modifier.fillMaxWidth(), style = PillStyle.Mist, enabled = !busy)
        }
    }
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

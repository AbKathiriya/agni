package com.akash.agni.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.ui.components.AgniCard
import com.akash.agni.ui.components.Muted
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * [manual] = Settings: always visible, with a "Check for updates" button.
 * Otherwise (Today screen): checks quietly and only appears when there is something to install.
 */
@Composable
fun UpdateCard(manual: Boolean) {
    val context = LocalContext.current
    val updater = context.container.updater
    val state by updater.state.collectAsStateWithLifecycle()

    fun install(ready: UpdateState.Ready) {
        // The permission is asked once: he comes back and taps Install again.
        if (!updater.canInstall()) context.startActivity(updater.allowInstallsIntent())
        else updater.installIntent(ready)?.let { context.startActivity(it) }
    }

    LaunchedEffect(Unit) { if (!manual) updater.check() }

    val visible = manual || state is UpdateState.Available || state is UpdateState.Downloading ||
        state is UpdateState.Ready || (state as? UpdateState.Failed)?.release != null
    if (!visible) return

    AgniCard(color = if (manual) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
            Text(if (manual) "App updates" else "Update available", style = MaterialTheme.typography.titleMedium)
        }
        when (val s = state) {
            UpdateState.Idle, UpdateState.Checking, is UpdateState.UpToDate -> {
                Muted(
                    when (s) {
                        UpdateState.Checking -> "Checking…"
                        is UpdateState.UpToDate ->
                            "You have the latest build (${updater.currentVersionName}). Checked ${moment(s.checkedAt)}."
                        else -> "Installed: ${updater.currentVersionName}"
                    },
                )
                OutlinedButton(onClick = { updater.check(force = true) }, enabled = s != UpdateState.Checking) {
                    Text("Check for updates")
                }
            }
            is UpdateState.Failed -> {
                Text(s.error.text(::clock), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                val release = s.release
                if (release != null) {
                    Button(onClick = { updater.download(release) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Try again")
                    }
                } else {
                    updater.lastSuccess?.let { Muted("Last successful check ${moment(it)}.", style = MaterialTheme.typography.bodySmall) }
                    OutlinedButton(onClick = { updater.check(force = true) }) { Text("Check for updates") }
                }
            }
            is UpdateState.Available -> {
                val from = s.release.published?.let { ", from ${date(it.toEpochMilli())}" }.orEmpty()
                Muted("Build ${s.release.build}$from, ${size(s.release.sizeBytes)}. You have build ${updater.currentBuild}. Your data stays.")
                Button(onClick = { updater.download(s.release) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Update now") }
            }
            is UpdateState.Downloading -> {
                Muted("Downloading build ${s.release.build}… ${(s.progress * 100).toInt()}%")
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.Ready -> {
                Muted(
                    if (updater.canInstall()) "Build ${s.release.build} is downloaded. Tap Install and confirm."
                    else "Allow Agni to install updates (one time), then come back and tap Install.",
                )
                if (!s.signatureChecked) {
                    Muted("Agni could not check the signature. Android checks it when you install.", style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = { install(s) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Install") }
            }
        }
    }
}

private fun at(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

private fun clock(millis: Long): String = at(millis).format(DateTimeFormatter.ofPattern("HH:mm"))

private fun date(millis: Long): String = at(millis).format(DateTimeFormatter.ofPattern("d MMMM"))

/** "today at 14:05" or "on 20 December at 14:05". */
private fun moment(millis: Long): String =
    (if (at(millis).toLocalDate() == LocalDate.now()) "today" else "on ${date(millis)}") + " at ${clock(millis)}"

private fun size(bytes: Long): String = String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)

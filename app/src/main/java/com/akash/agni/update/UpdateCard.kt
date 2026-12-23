package com.akash.agni.update

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.ui.poster.MeterBar
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.poster.SheetCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The app's updates. On Today (`UpdateCard()`) it checks quietly and only appears when there is something to
 * install; in Settings ([manual]) it is always there, with the installed version and a button to check.
 */
@Composable
fun UpdateCard(manual: Boolean = false) {
    val context = LocalContext.current
    val updater = context.container.updater
    val state by updater.state.collectAsStateWithLifecycle()

    // Coming back from the "install unknown apps" switch must redraw the card.
    var canInstall by remember { mutableStateOf(updater.canInstall()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canInstall = updater.canInstall() }
    LaunchedEffect(Unit) { if (!manual) updater.check() }

    UpdateContent(
        state,
        InstalledApp(updater.currentVersionName, updater.currentBuild, updater.lastSuccess, canInstall),
        manual,
        onCheck = { updater.check(force = true) },
        onDownload = updater::download,
        onInstall = { ready ->
            // The permission is asked once: he comes back and taps Install again.
            if (!updater.canInstall()) context.startActivity(updater.allowInstallsIntent())
            else updater.installIntent(ready)?.let { context.startActivity(it) }
        },
    )
}

/** What is known about the app that runs now. */
data class InstalledApp(val version: String, val build: Long, val lastCheck: Long?, val canInstall: Boolean)

@Composable
fun UpdateContent(
    state: UpdateState,
    app: InstalledApp,
    manual: Boolean,
    onCheck: () -> Unit,
    onDownload: (Release) -> Unit,
    onInstall: (UpdateState.Ready) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = manual || state is UpdateState.Available || state is UpdateState.Downloading ||
        state is UpdateState.Ready || (state as? UpdateState.Failed)?.release != null
    if (!visible) return

    val colors = PosterTheme.colors
    SheetCard(modifier.fillMaxWidth()) {
        @Composable
        fun line(text: String, color: Color = colors.onSheetVariant) = Text(text, color = color, style = PosterType.detail)

        @Composable
        fun button(label: String, onClick: () -> Unit, style: PillStyle = PillStyle.Primary, enabled: Boolean = true) =
            PillButton(label, onClick, Modifier.fillMaxWidth().padding(top = 10.dp), style = style, enabled = enabled, height = 52.dp)

        val idle = state is UpdateState.Idle || state is UpdateState.Checking || state is UpdateState.UpToDate
        Text(
            if (idle || (state as? UpdateState.Failed)?.release == null && state is UpdateState.Failed) "Agni ${app.version}"
            else "Update available",
            style = PosterType.strong,
        )
        when (state) {
            UpdateState.Idle, UpdateState.Checking, is UpdateState.UpToDate -> {
                line(
                    when (state) {
                        UpdateState.Checking -> "Checking…"
                        is UpdateState.UpToDate -> "You have the latest build. Checked ${moment(state.checkedAt)}."
                        else -> app.lastCheck?.let { "Last checked ${moment(it)}." } ?: "Not checked yet."
                    },
                )
                button("Check for updates", onCheck, PillStyle.Accent, enabled = state != UpdateState.Checking)
            }
            is UpdateState.Failed -> {
                line(state.error.text(::clock), MaterialTheme.colorScheme.error)
                val release = state.release
                if (release != null) {
                    button("Try again", { onDownload(release) })
                } else {
                    app.lastCheck?.let { line("Last successful check ${moment(it)}.") }
                    button("Check for updates", onCheck, PillStyle.Accent)
                }
            }
            is UpdateState.Available -> {
                val from = state.release.published?.let { ", from ${date(it.toEpochMilli())}" }.orEmpty()
                line("Build ${state.release.build}$from, ${size(state.release.sizeBytes)}. You have build ${app.build}. Your data stays.")
                button("Update now", { onDownload(state.release) })
            }
            is UpdateState.Downloading -> {
                val percent = (state.progress * 100).toInt()
                line("Downloading build ${state.release.build}… $percent%")
                MeterBar(
                    state.progress, "$percent percent downloaded", Modifier.padding(top = 10.dp),
                    track = colors.sheet,
                )
            }
            is UpdateState.Ready -> {
                line(
                    if (app.canInstall) "Build ${state.release.build} is downloaded. Tap Install and confirm."
                    else "Allow Agni to install updates (one time), then come back and tap Install.",
                )
                if (!state.signatureChecked) line("Agni could not check the signature. Android checks it when you install.")
                button("Install", { onInstall(state) })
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

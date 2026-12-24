package com.akash.agni.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.akash.agni.coach.CoachAlerts
import com.akash.agni.coach.UsualTime
import com.akash.agni.coach.clock
import com.akash.agni.container
import com.akash.agni.data.CoachSettings
import com.akash.agni.domain.pastSessions
import com.akash.agni.domain.usualTime
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Sleep from Health Connect: not on this phone, not allowed yet, or read. */
enum class SleepAccess { UNAVAILABLE, ASK, GRANTED }

@Immutable
data class CoachCardState(
    val coach: CoachSettings = CoachSettings(),
    /** False when notifications are off for the app or for the coach. */
    val permitted: Boolean = true,
    /** One sentence for each thing the app has learned about your times. */
    val usual: List<String> = emptyList(),
    val sleep: SleepAccess = SleepAccess.UNAVAILABLE,
    /** Areas that hurt now. */
    val pain: List<String> = emptyList(),
    /** The answer to "Why did I get no alert?", once asked. */
    val why: String? = null,
)

/** Which time a tap changes. */
enum class CoachTime { MINE, QUIET_FROM, QUIET_TO }

class CoachCardActions(
    val gymAlerts: (Boolean) -> Unit = {},
    val useMyTime: (Boolean) -> Unit = {},
    val setTime: (CoachTime, LocalTime) -> Unit = { _, _ -> },
    val mealReminder: (Boolean) -> Unit = {},
    val weighReminder: (Boolean) -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val allowSleep: () -> Unit = {},
    val better: (String) -> Unit = {},
    val why: () -> Unit = {},
)

/** A time you set for yourself is used from then on, also when the app has learned another. */
fun CoachSettings.withTime(which: CoachTime, time: LocalTime): CoachSettings = when (which) {
    CoachTime.MINE -> copy(myTime = time, useMyTime = true)
    CoachTime.QUIET_FROM -> copy(quietFrom = time)
    CoachTime.QUIET_TO -> copy(quietTo = time)
}

/** Where "Allow notifications" has to go. */
enum class NotificationFix { ASK, APP_SETTINGS, CHANNEL_SETTINGS }

/** A permission question only helps from Android 13 on, while the permission is missing. */
fun notificationFix(sdk: Int, granted: Boolean, channelOff: Boolean): NotificationFix = when {
    sdk >= 33 && !granted -> NotificationFix.ASK
    channelOff -> NotificationFix.CHANNEL_SETTINGS
    else -> NotificationFix.APP_SETTINGS
}

private tailrec fun Context.activity(): Activity? =
    this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

private fun openNotificationSettings(context: Context, channel: Boolean) {
    val intent = Intent(
        if (channel) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS
    ).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (channel) intent.putExtra(Settings.EXTRA_CHANNEL_ID, CoachAlerts.CHANNEL)
    runCatching { context.startActivity(intent) }
}

/** What the app has learned, weekday by weekday, without saying the same sentence twice. */
fun usualSentences(byDay: List<UsualTime>, coach: CoachSettings): List<String> {
    val learned = byDay.filter { it.source != UsualTime.Source.CHOSEN }.map { it.sentence }.distinct()
    val mine = "Your gym time is set to ${clock(coach.myTime)}."
    return when {
        coach.useMyTime || learned.isEmpty() -> listOf(mine)
        byDay.any { it.source == UsualTime.Source.CHOSEN } -> learned + "Other days: your time, ${clock(coach.myTime)}."
        else -> learned
    }
}

/** The gym coach and reminder settings. Place it in the settings page. */
@Composable
fun CoachSettingsCard(modifier: Modifier = Modifier) {
    val activity = LocalContext.current.activity()
    val context = LocalContext.current.applicationContext
    val c = context.container
    val scope = rememberCoroutineScope()
    val coach by c.settings.coach.collectAsState(initial = null)
    val reports by c.pain.active.collectAsState(initial = emptyList())
    var resumes by remember { mutableIntStateOf(0) }
    var usual by remember { mutableStateOf(emptyList<String>()) }
    var sleep by remember { mutableStateOf(SleepAccess.UNAVAILABLE) }
    var why by remember { mutableStateOf<String?>(null) }
    // Permissions can change in the system settings while this screen is in the background.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumes++ }
    val settings = coach ?: return
    val permitted = remember(resumes) { c.coachAlerts.permitted() }

    LaunchedEffect(settings, resumes) {
        val today = c.today.now()
        val from = today.toEpochDay() - UsualTime.WEEKS * 7
        val sessions = pastSessions(c.db.workouts().sessions(from, today.toEpochDay()).first(), emptyList())
        val week = DayOfWeek.entries.map { day ->
            val date: LocalDate = today.plusDays(((day.value - today.dayOfWeek.value + 7) % 7).toLong())
            usualTime(date, sessions, ZoneId.systemDefault(), settings)
        }
        usual = usualSentences(week, settings)
        sleep = when {
            c.health.status() != HealthConnectManager.Status.AVAILABLE -> SleepAccess.UNAVAILABLE
            c.health.hasSleepPermission() -> SleepAccess.GRANTED
            else -> SleepAccess.ASK
        }
        why = null
    }

    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refused for good: Android shows no question any more, so only its settings can help.
        if (!granted && activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false) {
            openNotificationSettings(context, channel = false)
        }
        resumes++
        c.scope.launch { c.coachAlerts.replan() }
    }
    val health = rememberLauncherForActivityResult(c.health.permissionContract()) {
        resumes++
        c.brain.refresh()
    }
    fun allow() {
        val granted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val channelOff = NotificationManagerCompat.from(context).getNotificationChannelCompat(CoachAlerts.CHANNEL)
            ?.importance == NotificationManagerCompat.IMPORTANCE_NONE
        when (val fix = notificationFix(Build.VERSION.SDK_INT, granted, channelOff)) {
            NotificationFix.ASK -> notify.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> openNotificationSettings(context, fix == NotificationFix.CHANNEL_SETTINGS)
        }
    }
    fun save(change: (CoachSettings) -> CoachSettings) {
        scope.launch { c.settings.updateCoach(change) }
    }

    CoachSettingsContent(
        CoachCardState(settings, permitted, usual, sleep, reports.map { it.area }, why),
        CoachCardActions(
            gymAlerts = { on ->
                save { it.copy(gymAlerts = on, offerAnswered = true) }
                if (on && !permitted) allow()
            },
            useMyTime = { on ->
                c.scope.launch {
                    c.settings.updateCoach { it.copy(useMyTime = on) }
                    if (on) c.coachAlerts.timeChosen()
                }
            },
            setTime = { which, time ->
                c.scope.launch {
                    c.settings.updateCoach { it.withTime(which, time) }
                    if (which == CoachTime.MINE) c.coachAlerts.timeChosen()
                }
            },
            mealReminder = { on ->
                save { it.copy(mealReminder = on) }
                if (on && !permitted) allow()
            },
            weighReminder = { on ->
                save { it.copy(weighReminder = on) }
                if (on && !permitted) allow()
            },
            allowNotifications = ::allow,
            allowSleep = { health.launch(c.health.sleepRequest()) },
            better = { area -> scope.launch { c.pain.clear(area) } },
            why = { scope.launch { why = c.coachAlerts.whyNoAlert() } },
        ),
        modifier,
    )
}

@Composable
fun CoachSettingsContent(state: CoachCardState, actions: CoachCardActions, modifier: Modifier = Modifier) {
    val colors = PosterTheme.colors
    var picking by remember { mutableStateOf<CoachTime?>(null) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.mist).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Heading("Gym coach")
        Toggle("Gym alerts", "45 minutes before your usual time, and one later if you did not start.", state.coach.gymAlerts, actions.gymAlerts)
        if (!state.permitted) {
            Note("Notifications are off for Agni.")
            PillButton("Allow notifications", actions.allowNotifications, style = PillStyle.Accent, height = 48.dp, fontSize = 17.sp)
        }

        Heading("Your usual times")
        state.usual.forEach { Note(it) }
        Toggle("Use my time", "Instead of the learned times.", state.coach.useMyTime, actions.useMyTime)
        TimeRow("My time", state.coach.myTime) { picking = CoachTime.MINE }

        Heading("Quiet hours")
        TimeRow("From", state.coach.quietFrom) { picking = CoachTime.QUIET_FROM }
        TimeRow("To", state.coach.quietTo) { picking = CoachTime.QUIET_TO }

        Heading("Other reminders")
        Toggle("Log dinner", "At 8:45 pm, if fewer than two meals are logged.", state.coach.mealReminder, actions.mealReminder)
        Toggle("Weekly weigh-in", "In the morning of your usual weigh-in day.", state.coach.weighReminder, actions.weighReminder)
        Note("Never more than two alerts a day in total.")

        if (state.sleep != SleepAccess.UNAVAILABLE) {
            Heading("Sleep")
            if (state.sleep == SleepAccess.GRANTED) {
                Note("Without a journal entry, last night's sleep comes from Health Connect.")
            } else {
                Note("Optional: let the coach read last night's sleep.")
                PillButton("Allow sleep", actions.allowSleep, style = PillStyle.Accent, height = 48.dp, fontSize = 17.sp)
            }
        }

        if (state.pain.isNotEmpty()) {
            Heading("Something hurts")
            state.pain.forEach { area ->
                val name = area.replace('_', ' ')
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name.replaceFirstChar { it.titlecase(Locale.US) }, Modifier.weight(1f), style = PosterType.row)
                    PillButton("Better now", { actions.better(area) }, style = PillStyle.Accent, height = 44.dp, fontSize = 16.sp)
                }
            }
        }

        PillButton("Why did I get no alert?", actions.why, Modifier.fillMaxWidth(), style = PillStyle.Accent, height = 48.dp, fontSize = 17.sp)
        state.why?.let { Text(it, style = PosterType.row) }
    }

    picking?.let { which ->
        val now = when (which) {
            CoachTime.MINE -> state.coach.myTime
            CoachTime.QUIET_FROM -> state.coach.quietFrom
            CoachTime.QUIET_TO -> state.coach.quietTo
        }
        TimeDialog(now, onDismiss = { picking = null }) {
            picking = null
            actions.setTime(which, it)
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = 6.dp).semantics { heading() }, style = PosterType.heading)
}

@Composable
private fun Note(text: String) {
    Text(text, color = PosterTheme.colors.onSheetVariant, style = PosterType.detail)
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = PosterType.row)
            Note(detail)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun TimeRow(title: String, time: LocalTime, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, Modifier.weight(1f), style = PosterType.row)
        PillButton(clock(time), onClick, style = PillStyle.Accent, height = 44.dp, fontSize = 16.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(time: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val picker = rememberTimePickerState(time.hour, time.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimeInput(picker) },
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(picker.hour, picker.minute)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

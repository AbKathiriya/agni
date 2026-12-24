package com.akash.agni.wear.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akash.agni.player.Phase
import com.akash.agni.wear.PhoneSync
import com.akash.agni.wear.workout.WorkoutService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/** What the widget reads, and when it is drawn again. */
object WidgetUpdates {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun preferences(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    suspend fun read(context: Context): WidgetState {
        // Without an answer from the data layer the widget is still drawn, with what the app already has.
        withTimeoutOrNull(3_000) { PhoneSync.load(context) }
        val plan = PhoneSync.plan.value
        val today = LocalDate.now().toEpochDay()
        val running = WorkoutService.ui.value?.takeIf { it.summary == null }?.session
            // The system may have started the app only for the widget: the stored workout says it then.
            ?: WorkoutService.vault(context).store.load()?.takeIf { it.phase != Phase.DONE }
        val stored = preferences(context)
        val at = stored.getLong("finishedAt", 0L)
        val finished = if (at > 0) Finished(at, stored.getLong("finishedDay", 0L)) else null
        // An old plan: ask the phone once a day. Its answer redraws the widget (PhoneListenerService).
        if (plan?.day != today && stored.getLong("asked", 0L) != today) {
            stored.edit().putLong("asked", today).apply()
            withTimeoutOrNull(3_000) { PhoneSync.requestRefresh(context) }
        }
        return widgetState(plan, today, running?.let { Unfinished(it.title, it.planValue) }, finished)
    }

    fun completed(context: Context, at: Long) {
        preferences(context).edit()
            .putLong("finishedAt", at).putLong("finishedDay", LocalDate.now().toEpochDay()).apply()
    }

    suspend fun update(context: Context) {
        runCatching { withTimeoutOrNull(8_000) { TodayWidget().triggerUpdateAll(context.applicationContext) } }
    }

    fun refresh(context: Context) {
        val app = context.applicationContext
        scope.launch { update(app) }
    }

    /**
     * One alarm for the next midnight, set only while a widget is drawn. It does not wake the watch: it
     * arrives when the watch is next awake, which is the first time that anyone could see the widget.
     */
    fun scheduleMidnight(context: Context) {
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WidgetReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, pending)
    }
}

/** Midnight, and what loses or moves that alarm: a restart, an app update, a new time or time zone. */
class WidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetUpdates.update(context)
            } finally {
                pending.finish()
            }
        }
    }
}

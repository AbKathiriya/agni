package com.akash.agni.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.akash.agni.AppContainer
import com.akash.agni.domain.millisUntilMidnight
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest

/** What the widgets show, again each time the plan, the food, the workout or the date changes it. */
@OptIn(ExperimentalCoroutinesApi::class)
fun widgetStates(c: AppContainer): Flow<WidgetState> {
    val sessions = c.today.date.flatMapLatest { c.db.workouts().sessions(it.toEpochDay(), it.toEpochDay()) }
    return combine(c.brain.plan, c.engine.snapshot(), c.workout.session, c.workout.finished, sessions) {
            plan, food, session, finished, done ->
        widgetState(plan, food, session, finished?.failed == true, done)
    }.distinctUntilChanged()
}

/** Redraws the widgets on each change while the process lives. Without a widget it does nothing. */
suspend fun followWidgets(context: Context, c: AppContainer) {
    widgetStates(c).catch { }.collect { updateWidgets(context) }
}

suspend fun updateWidgets(context: Context) {
    if (!hasWidgets(context)) return
    runCatching {
        TodayWidget().updateAll(context)
        FoodWidget().updateAll(context)
    }
    scheduleMidnight(context)
}

fun hasWidgets(context: Context): Boolean {
    val manager = AppWidgetManager.getInstance(context) ?: return false
    return listOf(TodayWidgetReceiver::class.java, FoodWidgetReceiver::class.java)
        .any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
}

/**
 * A new day changes the widgets while the app is closed. The alarm does not wake the phone: it comes when the
 * phone is next awake, which is before anyone can look. A restart or an app update clears it, and then Android
 * updates each widget, which sets it again.
 */
fun scheduleMidnight(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
    val at = now.toInstant().toEpochMilli() + millisUntilMidnight(now) + 1_000
    context.getSystemService(AlarmManager::class.java)
        .setWindow(AlarmManager.RTC, at, WINDOW_MS, midnight(context))
}

fun cancelMidnight(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(midnight(context))

private fun midnight(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context, 0, Intent(context, TodayWidgetReceiver::class.java).setAction(AgniWidgetReceiver.ACTION_MIDNIGHT),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

private const val WINDOW_MS = 10 * 60_000L

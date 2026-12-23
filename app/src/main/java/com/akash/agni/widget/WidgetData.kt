package com.akash.agni.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.akash.agni.AppContainer
import com.akash.agni.data.AgniDatabase
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Engine
import com.akash.agni.domain.Today
import com.akash.agni.domain.millisUntilMidnight
import com.akash.agni.player.Session
import com.akash.agni.workout.Finished
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest

/** What the widgets show, again each time the plan, the food, the workout or the date changes it. */
fun widgetStates(c: AppContainer): Flow<WidgetState> =
    widgetStates(c.brain, c.engine, c.db, c.today, c.workout.session, c.workout.finished)

@OptIn(ExperimentalCoroutinesApi::class)
fun widgetStates(
    brain: CoachBrain,
    engine: Engine,
    db: AgniDatabase,
    today: Today,
    session: Flow<Session?>,
    finished: Flow<Finished?>,
): Flow<WidgetState> {
    val sessions = today.date.flatMapLatest { db.workouts().sessions(it.toEpochDay(), it.toEpochDay()) }
    return combine(brain.plan, engine.snapshot(), session, finished, sessions) { plan, food, running, ended, done ->
        widgetState(plan, food, running, ended?.failed == true, done)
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

package com.akash.agni.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import com.akash.agni.container
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Reads today and draws it. While Glance keeps the widget's session open, later changes redraw it too. */
abstract class AgniWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    @Composable
    protected abstract fun Content(state: WidgetState)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = context.container
        // The date, the time of day and last night's sleep may have changed since the plan was made.
        c.brain.refresh()
        val states = widgetStates(c).catch { emit(WidgetState.EMPTY) }
        val first = withTimeoutOrNull(5_000) { states.first() } ?: WidgetState.EMPTY
        val host = AppWidgetManager.getInstance(context)
            .getAppWidgetOptions(GlanceAppWidgetManager(context).getAppWidgetId(id))
            .getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY)
        provideContent {
            val state by states.collectAsState(first)
            Content(state.shownOn(host))
        }
    }
}

class TodayWidget : AgniWidget() {
    @Composable
    override fun Content(state: WidgetState) = TodayWidgetContent(state)
}

class FoodWidget : AgniWidget() {
    @Composable
    override fun Content(state: WidgetState) = FoodWidgetContent(state)
}

/**
 * Android itself sends an update after a restart and after an app update. This adds what it does not: a new
 * day ([ACTION_MIDNIGHT], see [scheduleMidnight]) and a changed clock or time zone.
 */
abstract class AgniWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action !in REDRAW) return
        val c = context.container
        c.brain.refresh()
        val pending = goAsync()
        c.scope.launch {
            try {
                updateWidgets(context.applicationContext)
            } finally {
                pending?.finish()
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduleMidnight(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!hasWidgets(context)) cancelMidnight(context)
    }

    companion object {
        const val ACTION_MIDNIGHT = "com.akash.agni.widget.MIDNIGHT"
        private val REDRAW = setOf(ACTION_MIDNIGHT, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }
}

class TodayWidgetReceiver : AgniWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

class FoodWidgetReceiver : AgniWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FoodWidget()
}

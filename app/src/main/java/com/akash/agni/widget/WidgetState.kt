package com.akash.agni.widget

import android.appwidget.AppWidgetProviderInfo
import com.akash.agni.data.DayKind
import com.akash.agni.data.WorkoutSession
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.TodayPlan
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.ui.today.TodayData
import com.akash.agni.ui.today.TodayMode
import com.akash.agni.ui.today.todayUi

/** What a button on the widget does. */
enum class WidgetAction { START, RESUME, TODAY, OPEN }

data class WidgetButton(val label: String, val action: WidgetAction)

/** The food lines, in the words of the Today screen. */
data class WidgetFood(val left: String, val protein: String)

/** Everything the widgets draw. There is no weight and no waist here: others can see a home screen. */
data class WidgetState(
    val kind: DayKind,
    val title: String,
    val detail: String? = null,
    val button: WidgetButton? = null,
    val food: WidgetFood? = null,
    /** What Start or Resume opens in the player. */
    val planValue: String = "",
    /** The day this was drawn for, so that a tap on an old widget does not start yesterday's workout. */
    val day: Long = 0,
) {
    companion object {
        /** Before the app has anything to show. */
        val EMPTY = WidgetState(DayKind.REST, "Open Agni", "Your day shows up here.")
        /** For a lock screen: no plan and no numbers. */
        val PRIVATE = WidgetState(DayKind.REST, "Agni", "Open the app to see today.")
    }
}

/**
 * The widgets' view of today. It takes its words and numbers from [todayUi], so that the widget and the Today
 * screen never disagree. [sessions] are today's workouts.
 */
fun widgetState(
    plan: TodayPlan?,
    food: Snapshot?,
    session: Session?,
    saveFailed: Boolean = false,
    sessions: List<WorkoutSession> = emptyList(),
): WidgetState {
    if (plan == null || food == null) return WidgetState.EMPTY
    val ui = todayUi(TodayData(plan, food, session, saveFailed, sessions))
    val workout = plan.advice.workout
    // todayUi offers a finished session again only when it could not be saved.
    val stored = session?.takeIf { it.phase != Phase.DONE || saveFailed }
    val detail = when (ui.mode) {
        TodayMode.WORKOUT -> workout?.let { "${it.title}, ${it.minutes} min" }
        TodayMode.ACTIVITY -> workout?.title
        TodayMode.REST -> "Rest day"
        // Today's own line also names the next workout, which is too long here.
        TodayMode.DONE -> ui.reason.substringBefore(" Next up:")
        TodayMode.RESUME -> stored?.let { "${it.title}, ${sets(it.setsDone)} done" }
        TodayMode.UNSAVED -> stored?.let { "${sets(it.setsDone)} still on your phone" }
    }
    val button = when (ui.mode) {
        TodayMode.WORKOUT -> WidgetButton("Start", WidgetAction.START)
        TodayMode.RESUME -> WidgetButton("Resume", WidgetAction.RESUME)
        TodayMode.ACTIVITY -> WidgetButton("Log activity", WidgetAction.TODAY)
        TodayMode.UNSAVED -> WidgetButton("Open", WidgetAction.OPEN)
        TodayMode.REST, TodayMode.DONE -> null
    }
    return WidgetState(
        kind = ui.kind,
        title = ui.title.replace('\n', ' '),
        detail = detail,
        button = button,
        food = WidgetFood(
            left = "${ui.foodAmount} ${ui.foodCaption}",
            protein = "${ui.more.protein} ${ui.more.proteinDetail}",
        ),
        planValue = ui.planValue,
        day = plan.date.toEpochDay(),
    )
}

private fun sets(n: Int) = if (n == 1) "1 set" else "$n sets"

/** A widget that sits on a lock screen shows nothing about you. [hostCategory] comes from the widget's options. */
fun WidgetState.shownOn(hostCategory: Int): WidgetState =
    if (hostCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD != 0) WidgetState.PRIVATE else this

/**
 * The workout a tap on Start or Resume opens, or null for the Today screen. A running workout always wins, so
 * a second one is never started; a widget drawn on another day starts nothing.
 */
fun startTarget(drawnDay: Long, today: Long, planValue: String, running: String?): String? =
    running ?: planValue.takeIf { drawnDay == today && it.isNotEmpty() }

/** What fits in a widget of a given size. */
data class WidgetShape(
    /** Text and buttons side by side. */
    val wide: Boolean,
    val detail: Boolean,
    val protein: Boolean,
    /** A narrow and low widget has no room for the headline next to both buttons. */
    val tiny: Boolean,
    val titleSp: Int,
    val titleLines: Int,
    val buttonDp: Int,
)

fun widgetShape(widthDp: Float, heightDp: Float): WidgetShape {
    val wide = widthDp >= 250
    return WidgetShape(
        wide = wide,
        detail = heightDp >= if (wide) 110 else 160,
        protein = heightDp >= if (wide) 150 else 200,
        tiny = !wide && heightDp < 130,
        titleSp = when {
            heightDp >= 220 -> 26
            heightDp >= 160 -> 20
            else -> 15
        },
        titleLines = if (heightDp >= 160) 2 else 1,
        buttonDp = when {
            heightDp >= 170 -> 40
            heightDp >= 130 -> 32
            else -> 28
        },
    )
}

package com.akash.agni.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.akash.agni.MainActivity
import com.akash.agni.coach.CoachAlerts
import com.akash.agni.coach.showScreen
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.route

/*
 * Where the widget buttons go. Each intent has its own data address: Android tells two PendingIntents apart by
 * everything but the extras, and before Android 10 Glance does not do that by itself.
 */

private const val EXTRA_DAY = "widget_day"
private const val EXTRA_PLAN = "widget_plan"

/** Opens the app where you left it. */
fun openApp(context: Context): Intent = Intent(context, MainActivity::class.java)
    .setData(Uri.parse("agni://widget/app"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** For a button that names something on Today; [openApp] would show the screen you left. */
fun openToday(context: Context): Intent = Intent(context, MainActivity::class.java)
    .setData(Uri.parse("agni://widget/today"))
    .showScreen(PosterTab.TODAY.route)

fun openFood(context: Context): Intent = Intent(context, MainActivity::class.java)
    .setData(Uri.parse("agni://widget/food"))
    .showScreen(PosterTab.FOOD.route)

/** Start and Resume go through [WidgetStartActivity], which looks at what is running at the time of the tap. */
fun startWorkout(context: Context, state: WidgetState): Intent = Intent(context, WidgetStartActivity::class.java)
    .setData(Uri.parse("agni://widget/start/${state.day}/${Uri.encode(state.planValue)}"))
    .putExtra(EXTRA_DAY, state.day)
    .putExtra(EXTRA_PLAN, state.planValue)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Where [WidgetStartActivity] sends you, see [startTarget]. */
fun afterStartTap(context: Context, tap: Intent, today: Long, running: String?): Intent {
    val plan = startTarget(tap.getLongExtra(EXTRA_DAY, -1), today, tap.getStringExtra(EXTRA_PLAN).orEmpty(), running)
    val app = Intent(context, MainActivity::class.java)
    return if (plan != null) app.showScreen(CoachAlerts.PLAYER, plan) else app.showScreen(PosterTab.TODAY.route)
}

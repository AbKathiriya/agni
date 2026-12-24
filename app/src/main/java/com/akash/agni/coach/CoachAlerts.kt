package com.akash.agni.coach

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akash.agni.MainActivity
import com.akash.agni.R
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.CoachAlert
import com.akash.agni.data.CoachSettings
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.data.SettingsStore
import com.akash.agni.domain.ActivityImporter
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.Today
import com.akash.agni.domain.TodayPlan
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Android side of the gym alerts and the other reminders. What to send is decided by [AlertPlanner] and
 * [Reminders]; this arms one alarm for the next moment, and when it rings it reads everything again and sends
 * only if that is still right.
 *
 * The alarm is exact when Android allows it: an inexact one can come an hour late, after the moment for the
 * alert has passed. Without the permission it is inexact but still delivered during Doze.
 *
 * The same alarm also rings at 4:05 each day, after the coach's day has started, to plan that day.
 */
class CoachAlerts(
    private val context: Context,
    private val db: AgniDatabase,
    private val settings: SettingsStore,
    private val brain: CoachBrain,
    private val schedule: Schedule,
    private val today: Today,
    private val scope: CoroutineScope,
    private val workoutRunning: () -> Boolean,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** When the workout that the watch records now started, or null. */
    private val watchStartedAt: suspend () -> Long? = { null },
) {
    private val notifications = NotificationManagerCompat.from(context)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val lock = Mutex()

    init {
        notifications.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("Gym coach").setDescription("Reminders to train, to log dinner and to weigh in").build(),
            )
        )
    }

    /** False when you switched the app's notifications or this channel off. */
    fun permitted(): Boolean = notifications.areNotificationsEnabled() &&
        notifications.getNotificationChannelCompat(CHANNEL)?.importance != NotificationManagerCompat.IMPORTANCE_NONE

    private class State(
        val now: Instant,
        val coach: CoachSettings,
        val plan: TodayPlan,
        val context: AlertContext,
        /** The planner's next gym alert, whether or not notifications are allowed. */
        val gym: PlannedAlert?,
        val reminders: List<Reminder>,
        /** When a running watch workout stops counting as running. */
        val watchUntil: Instant? = null,
    )

    private suspend fun read(): State {
        val zone = zone()
        val now = now()
        val date = today.now()
        val day = gymDay(now, zone)
        val coach = settings.coach.first()
        val plan = brain.plan.first { it.date == date }
        val log = db.coach().alertsSince(day.toEpochDay() - LOG_DAYS)
        val sent = log.map { SentAlert(Instant.ofEpochMilli(it.at), kindOf(it.kind), responseOf(it.response)) }
        val workoutDays = db.workouts().sessionsOnce(day.toEpochDay() - LOG_DAYS, date.toEpochDay())
            // A walk that the watch noticed by itself is not your training; a strength workout is.
            .filter { it.completed && (!it.imported || it.exerciseType in ActivityImporter.strengthTypes) }
            .mapTo(mutableSetOf()) { LocalDate.ofEpochDay(it.day) }
        // A watch that never said that it ended must not silence the coach for good.
        val watchUntil = watchStartedAt()?.let { Instant.ofEpochMilli(it).plus(WATCH_LIMIT) }?.takeIf { it > now }
        val context = AlertContext(
            now = now, zone = zone, advice = plan.advice, usual = plan.usual, log = sent, workoutDays = workoutDays,
            workoutRunning = workoutRunning() || watchUntil != null,
            settings = AlertSettings(coach.gymAlerts, coach.quietFrom, coach.quietTo),
        )
        // Between midnight and 4:00 the advice is already tomorrow's: nothing is planned then.
        if (day != date) return State(now, coach, plan, context, null, emptyList(), watchUntil)

        val gym = AlertPlanner.next(context)
        val sentToday = log.filter { it.day == day.toEpochDay() }
        val cap = if (AlertPlanner.ignoredDays(sent, workoutDays, day, zone) >= AlertPlanner.QUIETER_AFTER) 1
        else context.settings.maxPerDay
        // The gym comes first: keep a place for today's first gym alert while it is still to come.
        val kept = if (gym != null && gym.kind != AlertKind.LAST_CALL) 1 else 0
        val reminders = if (sentToday.size + kept >= cap) emptyList() else Reminders.next(
            now, zone, coach,
            meals = db.foodLogs().forRangeOnce(day.toEpochDay() - 7, day.toEpochDay())
                .groupBy { LocalDate.ofEpochDay(it.day) }.mapValues { (_, logs) -> logs.map { it.meal }.distinct().size },
            weighDays = db.measurements().all().first().filter { it.weightKg != null }.map { LocalDate.ofEpochDay(it.day) },
            sent = sentToday.mapNotNull { a -> ReminderKind.entries.firstOrNull { it.name == a.kind } }.toSet(),
        )
        return State(now, coach, plan, context, gym, reminders, watchUntil)
    }

    /** Arms the alarm for the next thing. Call after anything changes; it never sends by itself. */
    suspend fun replan() = lock.withLock { arm(read()) }

    /** The alarm rang: send what is due now, if it is still right, and arm the next one. */
    suspend fun onAlarm() = lock.withLock {
        val s = read()
        if (permitted()) {
            val soon = s.now.plusSeconds(60)
            val gym = s.gym?.takeIf { it.at <= soon }
            val other = s.reminders.firstOrNull { it.at <= soon }
            if (gym != null) send(s, gym) else if (other != null) send(s, other)
        }
        arm(read())
    }

    private fun arm(s: State) {
        if (s.context.workoutRunning || gymDay(s.now, s.context.zone) in s.context.workoutDays) notifications.cancel(ID_GYM)
        val wanted = if (permitted()) listOfNotNull(s.gym?.at, s.reminders.firstOrNull()?.at, s.watchUntil) else emptyList()
        val at = maxOf((wanted + nextDayStart(s.now, s.context.zone)).min(), s.now.plusSeconds(1))
        val ring = broadcast(ALARM, 0)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), ring)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), ring)
        }
    }

    private fun nextDayStart(now: Instant, zone: ZoneId): Instant {
        val local = LocalDateTime.ofInstant(now, zone)
        var t = local.toLocalDate().atTime(PLAN_AT)
        if (t <= local) t = t.plusDays(1)
        return t.atZone(zone).toInstant()
    }

    private suspend fun log(kind: String, s: State) = db.coach().insertAlert(
        CoachAlert(at = s.now.toEpochMilli(), kind = kind, day = gymDay(s.now, s.context.zone).toEpochDay())
    )

    private suspend fun send(s: State, alert: PlannedAlert) {
        val id = log(alert.kind.name, s)
        val planValue = s.plan.advice.planValue
        val workout = s.plan.advice.workout
        val day = gymDay(s.now, s.context.zone)
        val moveTo = moveTarget(day, planValue)
        val builder = base(alert.title, alert.text, id)
            .setLargeIcon(dayIcon(workout?.dayKind ?: DayKind.REST))
            .setContentIntent(open(RC_TAP, id, AlertResponse.TAPPED))
        for (action in alert.actions) {
            val pending = when (action) {
                AlertAction.START -> open(RC_START, id, AlertResponse.START, PLAYER, planValue)
                AlertAction.SHORT -> {
                    val short = brain.preview(SHORT_MINUTES, null).planValue
                    open(RC_SHORT, id, AlertResponse.SHORT, PLAYER, short)
                }
                AlertAction.TOMORROW -> if (moveTo == null) continue else broadcast(
                    TOMORROW, RC_TOMORROW,
                    Intent().putExtra(EXTRA_ALERT, id).putExtra(EXTRA_DAY, day.toEpochDay()).putExtra(EXTRA_PLAN, planValue),
                )
                // Opening the settings counts as a tap, so alerts start again.
                AlertAction.PICK_TIME -> open(RC_PICK, id, AlertResponse.TAPPED, "settings")
            }
            builder.addAction(0, action.label, pending)
        }
        post(ID_GYM, builder)
    }

    private suspend fun send(s: State, reminder: Reminder) {
        val id = log(reminder.kind.name, s)
        val (notification, screen, code) = when (reminder.kind) {
            ReminderKind.MEAL -> Triple(ID_MEAL, "food", RC_MEAL)
            ReminderKind.WEIGH -> Triple(ID_WEIGH, "you", RC_WEIGH)
        }
        post(
            notification,
            base(reminder.title, reminder.text, id).setContentIntent(open(code, id, AlertResponse.TAPPED, screen)),
        )
    }

    private fun base(title: String, text: String, id: Long) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_workout)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .setTimeoutAfter(TIMEOUT_MS)
        // A swipe: the answer stays "none", which counts as ignored from tomorrow on.
        .setDeleteIntent(broadcast(DISMISS, id.toInt()))

    private fun post(id: Int, builder: NotificationCompat.Builder) {
        try {
            notifications.notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    /** Opens the app, on the navigation route [screen] if there is one. */
    private fun open(code: Int, alert: Long, response: AlertResponse, screen: String? = null, plan: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_ALERT, alert)
            .putExtra(EXTRA_RESPONSE, response.name)
        // A new task, so that the navigation reads the link; without a link the running screen stays.
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        if (screen != null) intent.showScreen(screen, plan)
        return PendingIntent.getActivity(context, code, intent, FLAGS)
    }

    private fun broadcast(action: String, code: Int, extras: Intent? = null): PendingIntent {
        val intent = Intent(context, CoachReceiver::class.java).setAction(action)
        extras?.let(intent::putExtras)
        return PendingIntent.getBroadcast(context, code, intent, FLAGS)
    }

    /** The app was opened; if an alert did that, note your answer. Call it before the screens are built. */
    fun opened(intent: Intent?): Job? {
        if (intent == null) return null
        // Opened again from Recents: a button of an alert or of the widget was used already, and must not act
        // twice. The widget's Start has no response, only a screen.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) {
            intent.removeExtra(EXTRA_RESPONSE)
            intent.dropScreen()
            return null
        }
        val response = intent.getStringExtra(EXTRA_RESPONSE) ?: return null
        intent.removeExtra(EXTRA_RESPONSE)
        val id = intent.getLongExtra(EXTRA_ALERT, 0)
        if (response == AlertResponse.SHORT.name) brain.adjust(SHORT_MINUTES, null)
        if (response == AlertResponse.START.name || response == AlertResponse.SHORT.name) stayOnTodayIfChanged(intent)
        // A button does not close its notification by itself.
        if (response != AlertResponse.TAPPED.name) notifications.cancel(ID_GYM)
        return scope.launch {
            db.coach().respond(id, response)
            replan()
        }
    }

    /**
     * The alert can be hours old. If the coach now advises something else, open Today, which says why, and not
     * the old workout. This waits for the advice, because the screens read the intent as soon as they are built.
     */
    private fun stayOnTodayIfChanged(intent: Intent) {
        val wanted = intent.getBundleExtra(NAV_EXTRAS)?.getString("plan") ?: return
        val advice = runBlocking {
            withTimeoutOrNull(ADVICE_WAIT_MS) {
                brain.refresh()
                brain.plan.first { it.date == today.now() }.advice
            }
        } ?: return
        if (advice.workout == null || advice.planValue != wanted) intent.dropScreen()
    }

    /** Everything that reaches [CoachReceiver]. */
    suspend fun handle(intent: Intent) {
        when (intent.action) {
            ALARM -> onAlarm()
            TOMORROW -> moveToTomorrow(intent)
            UNDO -> undo(intent)
            else -> replan()
        }
    }

    /** The first day after [from], within a week, that has no strength workout; null when [planValue] is not one. */
    private suspend fun moveTarget(from: LocalDate, planValue: String): LocalDate? {
        if (Plan.fromValue(planValue)?.isStrength != true) return null
        val overrides = settings.settings.first().planOverrides
        return (1L..6L).map(from::plusDays).firstOrNull { Plan.forDate(it, overrides)?.isStrength != true }
    }

    private suspend fun moveToTomorrow(intent: Intent) {
        val alert = intent.getLongExtra(EXTRA_ALERT, 0)
        val planValue = intent.getStringExtra(EXTRA_PLAN) ?: return
        val day = gymDay(now(), zone())
        if (intent.getLongExtra(EXTRA_DAY, 0) != day.toEpochDay()) {
            notifications.cancel(ID_GYM)
            return
        }
        lock.withLock {
            val s = read()
            val target = moveTarget(day, planValue)
            if (target == null || AlertPlanner.tomorrowUsed(s.context, day) >= AlertPlanner.TOMORROW_PER_WEEK) {
                post(ID_GYM, base("Not moved", "You can move a workout two times a week.", alert))
                return@withLock
            }
            val overrides = settings.settings.first().planOverrides
            val wasToday = Plan.valueOf(Plan.forDate(day, overrides))
            val wasThen = Plan.valueOf(Plan.forDate(target, overrides))
            // Today's own workout changes places with that day; a missed one only takes the new day.
            if (wasToday == planValue) schedule.swap(day, target) else schedule.set(target, Plan.fromValue(planValue))
            db.coach().respond(alert, AlertResponse.TOMORROW.name)
            val name = target.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
            val undo = Intent()
                .putExtra(EXTRA_ALERT, alert)
                .putExtra(EXTRA_DAY, day.toEpochDay())
                .putExtra(EXTRA_TARGET, target.toEpochDay())
                .putExtra(EXTRA_WAS_TODAY, wasToday)
                .putExtra(EXTRA_WAS_THEN, wasThen)
            post(
                ID_GYM,
                base("Moved to $name.", "Your plan is updated.", alert).setOnlyAlertOnce(true)
                    .addAction(0, "Undo", broadcast(UNDO, RC_UNDO, undo)),
            )
        }
        replan()
    }

    private suspend fun undo(intent: Intent) {
        val wasToday = intent.getStringExtra(EXTRA_WAS_TODAY) ?: return
        val wasThen = intent.getStringExtra(EXTRA_WAS_THEN) ?: return
        schedule.set(LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DAY, 0)), Plan.fromValue(wasToday))
        schedule.set(LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_TARGET, 0)), Plan.fromValue(wasThen))
        // No longer a move (it does not count toward the two), but still an answer.
        db.coach().respond(intent.getLongExtra(EXTRA_ALERT, 0), AlertResponse.TAPPED.name)
        notifications.cancel(ID_GYM)
        replan()
    }

    /** You set your own gym time: that answers "Is there a better time?", so paused alerts start again. */
    suspend fun timeChosen() {
        val last = db.coach().alertsSince(today.now().toEpochDay() - LOG_DAYS)
            .lastOrNull { kindOf(it.kind) != AlertKind.OTHER }
        if (last != null && responseOf(last.response) == AlertResponse.NONE) db.coach().respond(last.id, AlertResponse.TAPPED.name)
        replan()
    }

    /** For the settings: why nothing came today, or when the next one comes. */
    suspend fun whyNoAlert(): String = lock.withLock {
        val s = read()
        WhyNoAlert.answer(s.context, permitted(), s.gym, s.context.zone)
    }

    private fun kindOf(name: String) = AlertKind.entries.firstOrNull { it.name == name } ?: AlertKind.OTHER

    private fun responseOf(name: String) = AlertResponse.entries.firstOrNull { it.name == name } ?: AlertResponse.NONE

    companion object {
        const val CHANNEL = "coach"
        const val ID_GYM = 51
        const val ID_MEAL = 52
        const val ID_WEIGH = 53
        const val ALARM = "com.akash.agni.coach.ALARM"
        const val TOMORROW = "com.akash.agni.coach.TOMORROW"
        const val UNDO = "com.akash.agni.coach.UNDO"
        const val DISMISS = "com.akash.agni.coach.DISMISS"
        const val EXTRA_ALERT = "coach_alert"
        const val EXTRA_RESPONSE = "coach_response"
        private const val EXTRA_DAY = "coach_day"
        private const val EXTRA_PLAN = "coach_plan"
        private const val EXTRA_TARGET = "coach_target"
        private const val EXTRA_WAS_TODAY = "coach_was_today"
        private const val EXTRA_WAS_THEN = "coach_was_then"

        const val PLAYER = "player/{plan}"

        private const val SHORT_MINUTES = 20
        /** Enough for the ignored count and the two moves a week. */
        private const val LOG_DAYS = 60L
        private const val TIMEOUT_MS = 6 * 60 * 60_000L
        private const val ADVICE_WAIT_MS = 2_000L
        private val WATCH_LIMIT: Duration = Duration.ofHours(3)
        private val PLAN_AT: LocalTime = LocalTime.of(DAY_STARTS_HOUR, 5)
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        private const val RC_TAP = 1
        private const val RC_START = 2
        private const val RC_SHORT = 3
        private const val RC_TOMORROW = 4
        private const val RC_PICK = 5
        private const val RC_UNDO = 6
        private const val RC_MEAL = 7
        private const val RC_WEIGH = 8
    }
}

private const val NAV_IDS = "android-support-nav:controller:deepLinkIds"
private const val NAV_EXTRAS = "android-support-nav:controller:deepLinkExtras"

private fun Intent.dropScreen() {
    removeExtra(NAV_IDS)
    removeExtra(NAV_EXTRAS)
}

/**
 * Makes [intent][this] open the navigation route [route] of AgniNav (for the player with its [plan]). The
 * navigation reads this from the activity's intent when it builds its graph, so no route needs a link of its
 * own. These are the extras that NavDeepLinkBuilder writes; it cannot be used here, because the graph exists
 * only inside Compose. A destination's id comes from its route. CoachLinkTest checks all of this.
 */
fun Intent.showScreen(route: String, plan: String? = null): Intent {
    fun id(route: String) = "android-app://androidx.navigation/$route".hashCode()
    // The graph itself (it has no route, so its id is 0), then the screen.
    putExtra(NAV_IDS, intArrayOf(0, id(route)))
    if (plan != null) putExtra(NAV_EXTRAS, Bundle().apply { putString("plan", plan) })
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    return this
}

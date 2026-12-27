package com.akash.agni.workout

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akash.agni.MainActivity
import com.akash.agni.R
import com.akash.agni.data.Kind
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import com.akash.agni.player.Cue
import com.akash.agni.player.Phase
import com.akash.agni.player.Session
import com.akash.agni.player.SessionEngine

/**
 * Everything that reaches you outside the player screen: the ongoing notification, the alarm that wakes the
 * app at the end of a timer, the "Rest is over" alert and vibration.
 *
 * No foreground service: nothing has to run between two timers. The countdown is drawn by the system
 * (chronometer), the session is on disk, and the alarm starts the process again if Android dropped it. A
 * service would add a permission and a service type that does not fit, and would gain nothing.
 *
 * Exact alarms: USE_EXACT_ALARM (Android 13+) is granted at install, which suits a rest timer in an app that
 * is installed from GitHub; SCHEDULE_EXACT_ALARM would be off until you found it in system settings. Google
 * Play accepts USE_EXACT_ALARM only for alarm, timer and calendar apps, so look at this again before a Play
 * release. Android 12 uses SCHEDULE_EXACT_ALARM (on by default there). Without it the alarm is inexact and
 * the alert can be late, but the workout stays correct because timers store their end time.
 */
class WorkoutAlerts(private val context: Context) {
    private val notifications = NotificationManagerCompat.from(context)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /** The watch runs the same workout and buzzes by itself, so the phone's alert is not repeated there. */
    @Volatile var watchShowsIt = false

    init {
        notifications.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CHANNEL_WORKOUT, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName("Workout").setDescription("The running workout and its rest timer").build(),
                NotificationChannelCompat.Builder(CHANNEL_REST, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("Rest is over").setDescription("Sound and vibration when a timer ends")
                    .setVibrationEnabled(true).setVibrationPattern(longArrayOf(0, 400, 200, 400)).build(),
            )
        )
    }

    /** Arms the alarm for the next thing to say, or cancels it when no timer runs. */
    fun schedule(s: Session?, now: Long) {
        val alarm = broadcast(WorkoutReceiver.ALARM)
        // In a rest only the end matters; the half-way cue is for the visible screen and would cost an alarm.
        val at = s?.let { if (it.phase == Phase.REST) it.phaseEndsAt else SessionEngine.nextCueAt(it, now) }
        if (at == null) {
            alarms.cancel(alarm)
        } else if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)
        }
    }

    /** The ongoing, silent notification; null removes it. */
    fun showOngoing(s: Session?, now: Long, unit: WeightUnit) {
        if (s == null) {
            notifications.cancel(ID_ONGOING)
            return
        }
        val b = s.shownBlock
        val builder = base(CHANNEL_WORKOUT)
            .setContentTitle(b.exercise.name)
            .setContentText(line(s, unit))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
        val end = s.phaseEndsAt
        if (end != null && end > now) {
            // Drawn by the system each second, so nothing here has to run.
            builder.setShowWhen(true).setWhen(end).setUsesChronometer(true).setChronometerCountDown(true)
        }
        when {
            s.isPaused -> builder.addAction(0, "Resume", broadcast(WorkoutReceiver.PAUSE))
            s.phase == Phase.REST -> {
                builder.addAction(0, "Skip rest", broadcast(WorkoutReceiver.SKIP_REST))
                builder.addAction(0, "+15 s", broadcast(WorkoutReceiver.ADD_REST))
            }
            else -> builder.addAction(0, "Done set", broadcast(WorkoutReceiver.DONE_SET))
        }
        post(ID_ONGOING, builder)
    }

    /** One vibration on screen, or one alert with sound when the app is not visible; never both. */
    fun cue(cues: List<Cue>, s: Session, visible: Boolean, unit: WeightUnit) {
        if (visible) {
            cues.forEach { cue ->
                when (cue) {
                    Cue.COUNTDOWN -> vibrate(40)
                    Cue.SWITCH_SIDES, Cue.HARD, Cue.EASY -> vibrate(150)
                    Cue.WORK_END, Cue.REST_END -> vibrate(400)
                    Cue.HALF_REST -> Unit
                }
            }
            return
        }
        val cue = cues.lastOrNull { it == Cue.WORK_END || it == Cue.REST_END }
            ?: cues.lastOrNull { it == Cue.SWITCH_SIDES || it == Cue.HARD || it == Cue.EASY }
            ?: return
        val title = when (cue) {
            Cue.REST_END -> "Rest is over"
            Cue.WORK_END -> if (s.phase == Phase.DONE) "Workout done" else "Time is up"
            Cue.SWITCH_SIDES -> "Switch sides"
            Cue.HARD -> "Go hard"
            else -> "Go easy"
        }
        if (!notifications.areNotificationsEnabled()) {
            vibrate(400)
            return
        }
        val builder = base(CHANNEL_REST).setContentTitle(title).setAutoCancel(true).setTimeoutAfter(ALERT_MS)
            .setLocalOnly(watchShowsIt)
        if (s.phase != Phase.DONE) builder.setContentText("${s.shownBlock.exercise.name}. ${line(s, unit)}")
        post(ID_ALERT, builder)
    }

    fun clearAlert() = notifications.cancel(ID_ALERT)

    /** "Set 2 of 3 · 12 reps · 20 lb", with "Rest" or "Paused" in front. */
    private fun line(s: Session, unit: WeightUnit): String {
        val b = s.shownBlock
        val set = if (s.phase == Phase.REST) s.nextSet else s.set
        return listOfNotNull(
            if (s.isPaused) "Paused" else if (s.phase == Phase.REST) "Rest" else null,
            if (set == 0) "Warm-up set" else "Set $set of ${b.sets}",
            if (b.kind == Kind.REPS) "${s.reps} reps" else null,
            if (b.kind == Kind.REPS && s.weightKg > 0) "${unit.fromKg(s.weightKg).oneDp()} ${unit.label}" else null,
        ).joinToString(" · ")
    }

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_workout)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setCategory(NotificationCompat.CATEGORY_WORKOUT)
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                FLAGS,
            )
        )

    private fun broadcast(action: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, WorkoutReceiver::class.java).setAction(action), FLAGS,
    )

    /** Without the permission there is simply no notification. */
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        try {
            notifications.notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    /** Marked as an alarm, so that Android also lets it through from the background. */
    private fun vibrate(ms: Long) {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        @Suppress("DEPRECATION")
        v?.vibrate(
            VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    companion object {
        const val CHANNEL_WORKOUT = "workout"
        const val CHANNEL_REST = "rest_over"
        const val ID_ONGOING = 41
        const val ID_ALERT = 42
        private const val ALERT_MS = 60_000L
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}

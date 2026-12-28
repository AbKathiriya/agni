package com.akash.agni.wear.workout

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.akash.agni.R
import com.akash.agni.wear.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Running on your phone", once per workout. The phone opens this app by itself when a workout starts there, so
 * this is for when that did not work. Android does not let an app start its heart-rate service from the
 * background: only the open app can take the workout over.
 */
object FollowNotice {
    private const val CHANNEL = "phone_workout"
    private const val ID = 8
    private const val WAIT_MS = 4_000L
    private const val GONE_AFTER_MS = 20 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun showSoon(context: Context) {
        val app = context.applicationContext
        scope.launch {
            delay(WAIT_MS)
            show(app)
        }
    }

    private fun show(context: Context) {
        val session = WorkoutService.offered.value?.session ?: return
        val seen = context.getSharedPreferences("follow", Context.MODE_PRIVATE)
        if (seen.getLong("startedAt", 0) == session.startedAt) return
        seen.edit().putLong("startedAt", session.startedAt).apply()
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Workout on your phone", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 2,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_agni)
            .setContentTitle(session.title)
            .setContentText("Running on your phone. Tap to follow it here.")
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setLocalOnly(true)
            .setAutoCancel(true)
            .setTimeoutAfter(GONE_AFTER_MS)
            .setContentIntent(open)
            .build()
        // Without the permission there is simply no notification.
        runCatching { nm.notify(ID, notice) }
    }

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(ID)
}

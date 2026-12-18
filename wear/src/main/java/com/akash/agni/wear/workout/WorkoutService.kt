package com.akash.agni.wear.workout

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.health.services.client.data.ExerciseType
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.akash.agni.R
import com.akash.agni.data.Plan
import com.akash.agni.data.Workout
import com.akash.agni.sync.WatchSession
import com.akash.agni.wear.MainActivity
import com.akash.agni.wear.PhoneSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns the running workout. A foreground service with an Ongoing Activity, so the timer, rest buzzes and
 * heart rate keep going with the screen off, and raising your wrist brings Agni back.
 */
class WorkoutService : LifecycleService() {

    companion object {
        private const val EXTRA_PLAN = "plan"
        private const val EXTRA_FOREGROUND = "foreground"
        private const val CHANNEL = "workout"
        private const val NOTIFICATION_ID = 7

        private val _engine = MutableStateFlow<WorkoutEngine?>(null)
        val engine: StateFlow<WorkoutEngine?> = _engine.asStateFlow()

        /** Sensors or activity permission: needed for heart rate and for a "health" foreground service. */
        fun canMeasure(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.BODY_SENSORS) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context, planValue: String) {
            if (_engine.value != null) return
            val foreground = canMeasure(context)
            val intent = Intent(context, WorkoutService::class.java)
                .putExtra(EXTRA_PLAN, planValue)
                .putExtra(EXTRA_FOREGROUND, foreground)
            if (foreground) ContextCompat.startForegroundService(context, intent) else context.startService(intent)
        }

        /** After the summary: forget the workout and stop the service. */
        fun close(context: Context) {
            _engine.value = null
            context.stopService(Intent(context, WorkoutService::class.java))
        }
    }

    private var tracker: ExerciseTracker? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (_engine.value != null) return START_NOT_STICKY
        val planValue = intent?.getStringExtra(EXTRA_PLAN)
        val workout = planValue?.let { Plan.fromValue(it) }
        if (planValue == null || workout == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.getBooleanExtra(EXTRA_FOREGROUND, false) == true) goForeground(workout.title)

        val engine = WorkoutEngine(
            workout = workout,
            planValue = planValue,
            hints = PhoneSync.todayPlan()?.hints ?: PhoneSync.plan.value?.hints.orEmpty(),
            unit = PhoneSync.unit(),
            scope = lifecycleScope,
            buzz = ::buzz,
            onEnd = ::onWorkoutEnd,
        )
        _engine.value = engine

        val t = ExerciseTracker(this, engine::onHeartRate, engine::onCalories)
        tracker = t
        lifecycleScope.launch { t.start(exerciseType(workout)) }
        return START_NOT_STICKY
    }

    private fun exerciseType(w: Workout): ExerciseType = when {
        w.id == Plan.activity.id -> ExerciseType.WORKOUT
        w.cardioOnly -> ExerciseType.WALKING
        else -> ExerciseType.STRENGTH_TRAINING
    }

    private suspend fun onWorkoutEnd(session: WatchSession?): Boolean {
        tracker?.stop()
        tracker = null
        val queued = session?.let { PhoneSync.sendSession(this, it) } ?: false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        return queued
    }

    private fun goForeground(title: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Workout", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_agni)
            .setContentTitle(title)
            .setContentText("Workout in progress")
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
        OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, builder)
            .setStaticIcon(R.drawable.ic_stat_agni)
            .setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate(title).build())
            .build()
            .apply(applicationContext)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, builder.build(), type) }
    }

    override fun onDestroy() {
        // System stopped us mid-workout: release the sensors.
        tracker?.let { t -> CoroutineScope(Dispatchers.Default).launch { t.stop() } }
        tracker = null
        super.onDestroy()
    }

    private fun buzz(ms: Long) {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

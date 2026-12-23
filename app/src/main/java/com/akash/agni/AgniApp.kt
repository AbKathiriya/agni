package com.akash.agni

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Guide
import com.akash.agni.data.Seeder
import com.akash.agni.data.SettingsStore
import com.akash.agni.domain.ActivityImporter
import com.akash.agni.domain.Coach
import com.akash.agni.domain.CoachBrain
import com.akash.agni.domain.Engine
import com.akash.agni.domain.PainLog
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.SessionSaver
import com.akash.agni.domain.Today
import com.akash.agni.health.HealthConnectManager
import com.akash.agni.update.Updater
import com.akash.agni.wear.WearSync
import com.akash.agni.workout.ActiveWorkout
import com.akash.agni.workout.AppVisibility
import com.akash.agni.workout.WorkoutAlerts
import com.akash.agni.player.SessionStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Simple manual dependency container; one instance for the whole app. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AgniDatabase.build(context)
    val settings = SettingsStore(context)
    val health = HealthConnectManager(context)
    /** The current date, see [Today]. */
    val today = Today()
    val engine = Engine(db, settings, today)
    val updater = Updater(context)
    val importer = ActivityImporter(db, health, settings)
    val coach = Coach(db, health)
    val schedule = Schedule(settings)
    val pain = PainLog()
    /** How to do each exercise (assets/guide.json), read on first use. */
    val guide by lazy { Guide.load(context.assets::open) }
    /** What to do today, and why. */
    val brain = CoachBrain(db, settings, today)
    val sessions = SessionSaver(db, health, engine)
    /** Galaxy Watch companion: sends today's plan to the watch and saves workouts done on it. */
    val wear = WearSync(context, db, settings, engine, sessions)
    /** The running workout; outlives the player screen and the process (see the session file). */
    val workout = ActiveWorkout(
        SessionStore(File(context.filesDir, "session.json")), db, settings.settings.map { it.weightUnit },
        sessions, WorkoutAlerts(context), scope, afterSave = { wear.pushToday() },
    )

    init {
        scope.launch { settings.ensurePlanStart() }
        scope.launch {
            settings.ensureStartDay()
            Seeder(context, db).seedIfEmpty()
        }
        scope.launch { today.followMidnight() }
        scope.launch {
            settings.ensureStartDay()
            engine.keepRecords()
        }
        // Keep the watch's plan current whenever the plan, weight unit or date changes (and once at start).
        scope.launch {
            val plan = settings.settings.map { it.planOverrides to it.weightUnit }.distinctUntilChanged()
            combine(today.date, plan, ::Pair).collect { wear.pushToday() }
        }
    }
}

class AgniApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        watchTheDate()
        registerActivityLifecycleCallbacks(AppVisibility(container.workout::setVisible))
    }

    /** Reads the date again when the app comes to the foreground and when the clock or time zone changes. */
    private fun watchTheDate() {
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                container.today.now()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                container.today.now()
            }
        }
        ContextCompat.registerReceiver(this, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
}

val Context.container: AppContainer get() = (applicationContext as AgniApp).container

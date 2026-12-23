package com.akash.agni

import android.app.Application
import android.content.Context
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Seeder
import com.akash.agni.data.SettingsStore
import com.akash.agni.domain.ActivityImporter
import com.akash.agni.domain.Coach
import com.akash.agni.domain.Engine
import com.akash.agni.domain.Schedule
import com.akash.agni.domain.SessionSaver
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Simple manual dependency container; one instance for the whole app. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AgniDatabase.build(context)
    val settings = SettingsStore(context)
    val health = HealthConnectManager(context)
    val engine = Engine(db, settings)
    val updater = Updater(context)
    val importer = ActivityImporter(db, health, settings)
    val coach = Coach(db, health)
    val schedule = Schedule(settings)
    val sessions = SessionSaver(db, health, engine)
    /** Galaxy Watch companion: sends today's plan to the watch and saves workouts done on it. */
    val wear = WearSync(context, db, settings, engine, sessions)
    /** The running workout; outlives the player screen and the process (see the session file). */
    val workout = ActiveWorkout(
        SessionStore(File(context.filesDir, "session.json")), db, settings.settings.map { it.weightUnit },
        sessions, WorkoutAlerts(context), scope, afterSave = { wear.pushToday() },
    )

    init {
        scope.launch {
            settings.ensureStartDay()
            Seeder(context, db).seedIfEmpty()
        }
        // Keep the watch's plan current whenever the plan or weight unit changes (and once at start).
        scope.launch {
            settings.settings.map { it.planOverrides to it.weightUnit }.distinctUntilChanged().collect { wear.pushToday() }
        }
    }
}

class AgniApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(AppVisibility(container.workout::setVisible))
    }
}

val Context.container: AppContainer get() = (applicationContext as AgniApp).container

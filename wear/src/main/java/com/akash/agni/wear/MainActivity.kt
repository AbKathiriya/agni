package com.akash.agni.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.wear.ambient.AmbientLifecycleObserver
import com.akash.agni.wear.ui.AgniWearApp
import com.akash.agni.wear.ui.Dimmed
import com.akash.agni.wear.workout.WorkoutService
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    companion object {
        /** The widget's Start button: run today's workout. */
        const val ACTION_START_TODAY = "com.akash.agni.wear.START_TODAY"
        const val EXTRA_PLAN = "plan"
        const val EXTRA_DAY = "day"
    }

    /** The workout that the widget asked for, until the app has taken it. */
    private val startAsked = mutableStateOf<String?>(null)

    /** Bumped when the ongoing-workout icon reopens the app, so it jumps back to the player. */
    private val reopened = mutableIntStateOf(0)

    /** Set while the watch shows the app dimmed (always-on). */
    private val dimmed = mutableStateOf<Dimmed?>(null)

    /**
     * Keeps a workout on the screen when the wrist goes down, dimmed and redrawn about once a minute. The
     * workout itself and its buzzes are in the service and do not depend on this.
     */
    private val ambient = AmbientLifecycleObserver(
        this,
        object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                // Without a workout the watch face comes back, as with any other app.
                if (WorkoutService.ui.value == null) {
                    // Nothing is left to dim, and the app must not come back looking dimmed.
                    moveTaskToBack(true)
                    return
                }
                dimmed.value = Dimmed(burnIn = ambientDetails.burnInProtectionRequired)
            }

            override fun onUpdateAmbient() {
                dimmed.value = dimmed.value?.let { it.copy(tick = it.tick + 1) }
            }

            override fun onExitAmbient() {
                dimmed.value = null
            }
        },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambient)
        // A recreated activity and the recents list bring the old intent back: that is not a new tap.
        if (savedInstanceState == null) take(intent)
        setContent {
            AgniWearApp(reopened.intValue, dimmed.value, startAsked.value, onStartTaken = { startAsked.value = null })
        }
    }

    override fun onResume() {
        super.onResume()
        // In front and in use, whatever the last ambient callback said.
        dimmed.value = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reopened.intValue++
        take(intent)
    }

    private fun take(intent: Intent) {
        // A workout has just started on the phone: show it, also when the wrist is down.
        if (intent.action == Intent.ACTION_VIEW) setTurnScreenOn(true)
        if (intent.action != ACTION_START_TODAY || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        // A button drawn yesterday must not start yesterday's workout.
        if (intent.getLongExtra(EXTRA_DAY, -1) != LocalDate.now().toEpochDay()) return
        startAsked.value = intent.getStringExtra(EXTRA_PLAN)
    }
}

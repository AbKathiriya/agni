package com.akash.agni.workout

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akash.agni.container
import kotlinx.coroutines.launch

/** The timer alarm and the notification's buttons. Not exported: only the app's own PendingIntents reach it. */
class WorkoutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.container
        dispatch(c.workout, intent.action)
        // A set that ended the workout is saved now; keep the process until it is (the file covers a kill).
        val pending = goAsync()
        c.scope.launch {
            try {
                c.workout.awaitSave()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ALARM = "com.akash.agni.workout.ALARM"
        const val DONE_SET = "com.akash.agni.workout.DONE_SET"
        const val SKIP_REST = "com.akash.agni.workout.SKIP_REST"
        const val ADD_REST = "com.akash.agni.workout.ADD_REST"
        const val PAUSE = "com.akash.agni.workout.PAUSE"

        fun dispatch(workout: ActiveWorkout, action: String?) {
            when (action) {
                ALARM -> workout.onAlarm()
                DONE_SET -> workout.completeSet()
                SKIP_REST -> workout.skipRest()
                ADD_REST -> workout.addRest(15)
                PAUSE -> workout.togglePause()
            }
        }
    }
}

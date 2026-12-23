package com.akash.agni.coach

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akash.agni.container
import kotlinx.coroutines.launch

/**
 * The coach's alarm and notification buttons, and the system events after which alarms must be planned again
 * (restart, app update, time zone or clock change). Not exported: only the app and the system reach it.
 */
class CoachReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.container
        val pending = goAsync()
        c.scope.launch {
            try {
                c.coachAlerts.handle(intent)
            } finally {
                pending.finish()
            }
        }
    }
}

package com.akash.agni.wear

import com.akash.agni.container
import com.akash.agni.sync.WearPaths
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Wakes the phone app when the watch finishes a workout or asks for today's plan. */
class AgniWearService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        // Read everything out now: the buffer is released when this method returns.
        val waiting = mutableListOf<WaitingSession>()
        // The watch started or ended a workout: the gym alerts have to know.
        val running = events.any { it.dataItem.uri.path == WearPaths.RUNNING }
        for (e in events) {
            if (e.type != DataEvent.TYPE_CHANGED) continue
            val item = e.dataItem
            if (item.uri.path?.startsWith(WearPaths.SESSION_PREFIX) != true) continue
            val json = DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.KEY_JSON) ?: continue
            waiting += WaitingSession(item.uri, json)
        }
        if (running) runBlocking { withTimeoutOrNull(20_000) { applicationContext.container.coachAlerts.replan() } }
        if (waiting.isEmpty()) return
        val wear = applicationContext.container.wear
        // Listener callbacks run on a background thread, so blocking here is fine.
        runBlocking {
            withTimeoutOrNull(30_000) {
                // Only after a save: a new plan makes the watch send again, which must not loop on a failure.
                if (wear.receive(waiting, wear.dataLayer())) wear.pushToday()
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearPaths.REFRESH) return
        runBlocking { withTimeoutOrNull(20_000) { applicationContext.container.wear.pushToday() } }
    }
}

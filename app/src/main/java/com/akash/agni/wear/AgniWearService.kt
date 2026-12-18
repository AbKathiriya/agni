package com.akash.agni.wear

import android.net.Uri
import com.akash.agni.container
import com.akash.agni.sync.WearCodec
import com.akash.agni.sync.WearPaths
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Wakes the phone app when the watch finishes a workout or asks for today's plan. */
class AgniWearService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        // Read everything out now: the buffer is released when this method returns.
        val sessions = mutableListOf<Pair<Uri, String>>()
        for (e in events) {
            if (e.type != DataEvent.TYPE_CHANGED) continue
            val item = e.dataItem
            if (item.uri.path?.startsWith(WearPaths.SESSION_PREFIX) != true) continue
            val json = DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.KEY_JSON) ?: continue
            sessions += item.uri to json
        }
        if (sessions.isEmpty()) return
        val c = applicationContext.container
        val client = Wearable.getDataClient(this)
        // Listener callbacks run on a background thread, so blocking here is fine.
        runBlocking {
            withTimeoutOrNull(30_000) {
                for ((uri, json) in sessions) {
                    WearCodec.decodeSession(json)?.let { c.wear.importSession(it) }
                    runCatching { client.deleteDataItems(uri).await() }
                }
                c.wear.pushToday()
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearPaths.REFRESH) return
        runBlocking { withTimeoutOrNull(20_000) { applicationContext.container.wear.pushToday() } }
    }
}

package com.akash.agni.wear

import com.akash.agni.sync.WearPaths
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wakes the watch app when the phone confirms a workout, sends a plan or connects, so that unconfirmed
 * workouts are sent again without you opening Agni.
 */
class PhoneListenerService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        val relevant = events.any {
            val path = it.dataItem.uri.path.orEmpty()
            path == WearPaths.TODAY || path.startsWith(WearPaths.SAVED_PREFIX) ||
                (it.type == DataEvent.TYPE_DELETED && path.startsWith(WearPaths.SESSION_PREFIX))
        }
        if (relevant) flush()
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.nodes.isNotEmpty()) flush()
    }

    private fun flush() {
        // Listener callbacks run on a background thread, so blocking here is fine.
        runBlocking { withTimeoutOrNull(20_000) { PhoneSync.flush(applicationContext) } }
    }
}

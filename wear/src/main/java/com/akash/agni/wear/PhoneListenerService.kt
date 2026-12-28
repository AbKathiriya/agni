package com.akash.agni.wear

import com.akash.agni.sync.WearPaths
import com.akash.agni.wear.widget.WidgetUpdates
import com.akash.agni.wear.workout.FollowNotice
import com.akash.agni.wear.workout.WorkoutService
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wakes the watch app when the phone changes the running workout, so that both show the same, and when it
 * confirms a workout, sends a plan or connects, so that unconfirmed
 * workouts are sent again without you opening Agni.
 */
class PhoneListenerService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        val live = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WearPaths.LIVE }
            .mapNotNull { PhoneSync.phoneState(DataMapItem.fromDataItem(it.dataItem).dataMap.getString(WearPaths.KEY_JSON)) }
        if (live.isNotEmpty()) {
            runBlocking(Dispatchers.Main) { live.forEach { WorkoutService.receive(applicationContext, it) } }
            FollowNotice.showSoon(applicationContext)
        }
        val relevant = events.any {
            val path = it.dataItem.uri.path.orEmpty()
            path == WearPaths.TODAY || path.startsWith(WearPaths.SAVED_PREFIX) ||
                (it.type == DataEvent.TYPE_DELETED && path.startsWith(WearPaths.SESSION_PREFIX))
        }
        if (relevant) flush()
        // A new plan. Listener callbacks run on a background thread, so blocking here is fine.
        if (events.any { it.dataItem.uri.path == WearPaths.TODAY }) runBlocking { WidgetUpdates.update(applicationContext) }
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.nodes.isNotEmpty()) flush()
    }

    private fun flush() {
        // Listener callbacks run on a background thread, so blocking here is fine.
        runBlocking { withTimeoutOrNull(20_000) { PhoneSync.flush(applicationContext) } }
    }
}

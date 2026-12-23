package com.akash.agni.wear

import android.content.Context
import android.net.Uri
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.sync.WatchPlan
import com.akash.agni.sync.WatchSession
import com.akash.agni.sync.WearCodec
import com.akash.agni.sync.WearPaths
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/** Watch side of the phone link (see WearPaths). Everything here is best-effort. */
object PhoneSync {

    private val _plan = MutableStateFlow<WatchPlan?>(null)
    /** Latest plan the phone sent, if any (it can be from an earlier day). */
    val plan = _plan.asStateFlow()

    /** The phone's plan if it's for today. */
    fun todayPlan(): WatchPlan? = _plan.value?.takeIf { it.day == LocalDate.now().toEpochDay() }

    /** Today's workout: what the phone says (with your swaps), else the default weekly plan. null = rest day. */
    fun todayWorkout(): Workout? = todayPlan()?.let { Plan.fromValue(it.planValue) } ?: Plan.forDay(LocalDate.now().dayOfWeek)

    fun unit(): WeightUnit = _plan.value?.unit?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.KG

    internal fun offer(json: String?) {
        val p = json?.let { WearCodec.decodePlan(it) } ?: return
        if ((_plan.value?.sentAt ?: 0L) <= p.sentAt) _plan.value = p
    }

    /** Reads the plan stored on the watch (works offline). */
    suspend fun load(context: Context) {
        runCatching {
            val items = Wearable.getDataClient(context).getDataItems(Uri.parse("wear://*" + WearPaths.TODAY)).await()
            try {
                for (item in items) offer(DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.KEY_JSON))
            } finally {
                items.release()
            }
        }
    }

    /** Asks the phone to send a fresh plan (it wakes the phone app in the background). */
    suspend fun requestRefresh(context: Context) {
        runCatching {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val messages = Wearable.getMessageClient(context)
            for (node in nodes) runCatching { messages.sendMessage(node.id, WearPaths.REFRESH, ByteArray(0)).await() }
        }
    }

    /** Live updates while the app is open. Remove it with DataClient.removeListener. */
    val listener = DataClient.OnDataChangedListener { events ->
        for (e in events) {
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == WearPaths.TODAY) {
                offer(DataMapItem.fromDataItem(e.dataItem).dataMap.getString(WearPaths.KEY_JSON))
            }
        }
    }

    /** Queues a finished workout for the phone. True once the watch has stored it; it syncs when connected. */
    suspend fun sendSession(context: Context, s: WatchSession): Boolean = runCatching {
        val req = PutDataMapRequest.create(WearPaths.SESSION_PREFIX + s.startedAt)
        req.dataMap.putString(WearPaths.KEY_JSON, WearCodec.encode(s))
        Wearable.getDataClient(context).putDataItem(req.asPutDataRequest().setUrgent()).await()
        true
    }.getOrDefault(false)
}

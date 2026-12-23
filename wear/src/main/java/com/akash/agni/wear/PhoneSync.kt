package com.akash.agni.wear

import android.content.Context
import android.net.Uri
import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import com.akash.agni.sync.WatchPlan
import com.akash.agni.sync.WearCodec
import com.akash.agni.sync.WearPaths
import com.akash.agni.wear.sync.Courier
import com.akash.agni.wear.sync.Outbox
import com.akash.agni.wear.sync.SessionLink
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.File
import java.time.LocalDate

/** Watch side of the phone link (see WearPaths). Without a phone it quietly keeps what it has. */
object PhoneSync {

    private val _plan = MutableStateFlow<WatchPlan?>(null)
    /** Latest plan the phone sent, if any (it can be from an earlier day). */
    val plan = _plan.asStateFlow()

    /** The phone's plan if it's for today. */
    fun todayPlan(): WatchPlan? = _plan.value?.takeIf { it.day == LocalDate.now().toEpochDay() }

    /**
     * Today's workout: what the phone says (with your swaps), else the default weekly plan. null = rest day,
     * also when the phone changed a training day to rest.
     */
    fun todayWorkout(): Workout? {
        val value = todayPlan()?.planValue
        if (value == Plan.REST) return null
        return value?.let { Plan.fromValue(it) } ?: Plan.forDay(LocalDate.now().dayOfWeek)
    }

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

    fun outbox(context: Context) = Outbox(File(context.filesDir, "outbox"))

    /** Tells the phone that a workout runs here, so that it sends no gym alert; null takes that back. */
    suspend fun running(context: Context, startedAt: Long?, planValue: String = "") {
        runCatching {
            val client = Wearable.getDataClient(context)
            if (startedAt == null) {
                client.deleteDataItems(Uri.parse("wear://*" + WearPaths.RUNNING)).await()
            } else {
                val req = PutDataMapRequest.create(WearPaths.RUNNING)
                req.dataMap.putLong(WearPaths.KEY_STARTED, startedAt)
                req.dataMap.putString(WearPaths.KEY_PLAN, planValue)
                client.putDataItem(req.asPutDataRequest().setUrgent()).await()
            }
        }
    }

    private val flushLock = Mutex()

    /** Sends what the phone has not confirmed. Safe to call at any time. */
    suspend fun flush(context: Context) {
        flushLock.withLock {
            runCatching { Courier.flush(outbox(context), link(context.applicationContext), System.currentTimeMillis()) }
        }
    }

    private fun link(context: Context) = object : SessionLink {
        private val client = Wearable.getDataClient(context)

        private suspend fun ids(prefix: String): Set<Long>? = runCatching {
            val items = client.getDataItems(Uri.parse("wear://*$prefix"), DataClient.FILTER_PREFIX).await()
            try {
                items.mapNotNull { it.uri.lastPathSegment?.toLongOrNull() }.toSet()
            } finally {
                items.release()
            }
        }.getOrNull()

        override suspend fun confirmed() = ids(WearPaths.SAVED_PREFIX).orEmpty()

        override suspend fun waiting() = ids(WearPaths.SESSION_PREFIX)

        override suspend fun put(startedAt: Long, json: String) = runCatching {
            val req = PutDataMapRequest.create(WearPaths.SESSION_PREFIX + startedAt)
            req.dataMap.putString(WearPaths.KEY_JSON, json)
            // An unchanged item would not wake the phone again after a failed save.
            req.dataMap.putLong("sentAt", System.currentTimeMillis())
            client.putDataItem(req.asPutDataRequest().setUrgent()).await()
        }.isSuccess

        override suspend fun deleteConfirmation(startedAt: Long) {
            runCatching { client.deleteDataItems(Uri.parse("wear://*" + WearPaths.SAVED_PREFIX + startedAt)).await() }
        }
    }
}

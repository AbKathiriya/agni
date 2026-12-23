package com.akash.agni.wear.workout

import android.content.Context
import androidx.concurrent.futures.await
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseEndReason
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import kotlin.math.roundToInt

/**
 * Runs a Health Services exercise for the length of the workout, so heart rate is measured continuously
 * (about once a second) even with the screen off, plus total calories when the watch supports it.
 */
class ExerciseTracker(
    context: Context,
    private val onHeartRate: (Int) -> Unit,
    private val onCalories: (Double) -> Unit,
    /** The exercise ended and we did not end it. True if another app took it over. */
    private val onLost: (superseded: Boolean) -> Unit,
) {
    private val client = HealthServices.getClient(context.applicationContext).exerciseClient
    private var stopping = false

    /** Guards against an "ended" update that still belongs to an exercise from before. */
    private var seenRunning = false

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            if (stopping) return
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.let { onHeartRate(it.roundToInt()) }
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.total?.let(onCalories)
            val info = update.exerciseStateInfo
            if (!info.state.isEnded) {
                seenRunning = true
            } else if (seenRunning) {
                seenRunning = false
                onLost(info.endReason == ExerciseEndReason.AUTO_END_SUPERSEDED)
            }
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) {
            if (!stopping) onLost(false)
        }
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {}
    }

    /** Takes up our exercise that kept running while the app was gone. */
    fun attach(): Boolean = runCatching {
        seenRunning = true
        client.setUpdateCallback(callback)
    }.isSuccess

    /** Ends whatever another app records (Health Services allows one exercise) and starts ours. */
    suspend fun start(type: ExerciseType, heart: Boolean, activity: Boolean): Boolean = runCatching {
        val caps = client.getCapabilitiesAsync().await()
        val t = if (type in caps.supportedExerciseTypes) type else ExerciseType.WORKOUT
        val supported = caps.getExerciseTypeCapabilities(t).supportedDataTypes
        // Asking for a type without its permission would fail the whole exercise.
        val wanted = mutableSetOf<DataType<*, *>>()
        if (heart && DataType.HEART_RATE_BPM in supported) wanted += DataType.HEART_RATE_BPM
        if (activity && DataType.CALORIES_TOTAL in supported) wanted += DataType.CALORIES_TOTAL
        client.setUpdateCallback(callback)
        client.startExerciseAsync(
            ExerciseConfig.builder(t)
                .setDataTypes(wanted)
                .setIsAutoPauseAndResumeEnabled(false)
                .setIsGpsEnabled(false)
                .build()
        ).await()
        true
    }.getOrDefault(false)

    suspend fun stop() {
        stopping = true
        runCatching { client.endExerciseAsync().await() }
        runCatching { client.clearUpdateCallbackAsync(callback).await() }
    }

    companion object {
        /** For "Save" and "Discard" after a restart: our exercise may still be running. */
        suspend fun endOurs(context: Context) {
            if (owner(context) != Owner.OURS) return
            runCatching { HealthServices.getClient(context.applicationContext).exerciseClient.endExerciseAsync().await() }
        }

        suspend fun owner(context: Context): Owner = runCatching {
            val info = HealthServices.getClient(context.applicationContext).exerciseClient
                .getCurrentExerciseInfoAsync().await()
            when (info.exerciseTrackedStatus) {
                ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS -> Owner.OTHER
                ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS -> Owner.OURS
                else -> Owner.NONE
            }
        }.getOrDefault(Owner.NONE)
    }
}

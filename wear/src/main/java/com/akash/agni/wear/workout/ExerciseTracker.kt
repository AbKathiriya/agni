package com.akash.agni.wear.workout

import android.content.Context
import androidx.concurrent.futures.await
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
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
) {
    private val client = HealthServices.getClient(context.applicationContext).exerciseClient

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.let { onHeartRate(it.roundToInt()) }
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.total?.let(onCalories)
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) {}
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {}
    }

    /** Returns false if heart rate isn't available (permission denied, or another app owns the exercise). */
    suspend fun start(type: ExerciseType): Boolean = runCatching {
        val caps = client.getCapabilitiesAsync().await()
        val t = if (type in caps.supportedExerciseTypes) type else ExerciseType.WORKOUT
        val supported = caps.getExerciseTypeCapabilities(t).supportedDataTypes
        val wanted = mutableSetOf<DataType<*, *>>()
        if (DataType.HEART_RATE_BPM in supported) wanted += DataType.HEART_RATE_BPM
        if (DataType.CALORIES_TOTAL in supported) wanted += DataType.CALORIES_TOTAL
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
        runCatching { client.endExerciseAsync().await() }
        runCatching { client.clearUpdateCallbackAsync(callback).await() }
    }
}

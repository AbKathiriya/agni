package com.akash.agni.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.feature.ExperimentalFeatureAvailabilityApi
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import com.akash.agni.coach.SleepHours
import com.akash.agni.data.FoodLog
import com.akash.agni.data.Meal
import com.akash.agni.domain.MealTime
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Reads every page of a Health Connect query: one request returns at most 1,000 records. */
internal suspend fun <T> allPages(page: suspend (token: String?) -> Pair<List<T>, String?>): List<T> {
    val all = mutableListOf<T>()
    var token: String? = null
    do {
        val (records, next) = page(token)
        all += records
        token = next
    } while (!token.isNullOrEmpty())
    return all
}

/**
 * Health Connect is the single sync point: Samsung Health (with your Galaxy Watch) and Google Fit
 * both write into it. Every call is defensive: if Health Connect is missing or a permission was
 * revoked, the call returns null/false instead of crashing.
 */
class HealthConnectManager(private val context: Context) {

    enum class Status { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(NutritionRecord::class),
    )

    /** Optional, and asked for only by the coach settings, so it is not part of [permissions]. */
    val sleepPermission: String = HealthPermission.getReadPermission(SleepSessionRecord::class)

    /** Sleep, and reading it in the background where Health Connect can give that, for alerts. */
    @OptIn(ExperimentalFeatureAvailabilityApi::class)
    fun sleepRequest(): Set<String> {
        val background = client?.features?.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        return setOfNotNull(sleepPermission, HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND.takeIf { background })
    }

    suspend fun hasSleepPermission(): Boolean = has(sleepPermission)

    /** Hours slept in the night that ended on [day]. Null when unknown: no permission, no record or an error. */
    suspend fun lastNightSleepHours(day: LocalDate): Double? {
        val c = client ?: return null
        if (!has(sleepPermission)) return null
        return runCatching {
            val zone = ZoneId.systemDefault()
            val from = day.minusDays(1).atTime(18, 0).atZone(zone).toInstant()
            val to = day.atTime(14, 0).atZone(zone).toInstant()
            val records = c.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(from, to))).records
            SleepHours.of(records.map { it.startTime to it.endTime })
        }.getOrNull()
    }

    fun status(): Status = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> Status.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.NEEDS_UPDATE
        else -> Status.UNAVAILABLE
    }

    private val client: HealthConnectClient? by lazy {
        if (status() == Status.AVAILABLE) HealthConnectClient.getOrCreate(context) else null
    }

    fun permissionContract(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract()

    /** Opens the Play Store page to install or update Health Connect (needed on Android 13 and lower). */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW).apply {
        setPackage("com.android.vending")
        data = Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding")
        putExtra("overlay", true)
        putExtra("callerId", context.packageName)
    }

    suspend fun granted(): Set<String> =
        runCatching { client?.permissionController?.getGrantedPermissions() }.getOrNull() ?: emptySet()

    suspend fun hasAll(): Boolean = granted().containsAll(permissions)

    private suspend fun has(permission: String) = granted().contains(permission)

    data class Today(val steps: Long, val activeKcal: Double)

    /** A workout another app (Samsung Health, Google Fit…) recorded, with stats from its time window. */
    data class ExternalWorkout(
        val id: String,
        val app: String,
        val title: String?,
        val type: Int,
        val start: Instant,
        val end: Instant,
        val steps: Long?,
        val distanceM: Double?,
        val kcal: Double?,
        val avgHr: Int?,
    )

    /** Workouts recorded by other apps since [since]; Agni's own records are skipped. */
    suspend fun externalWorkouts(since: Instant, bmrPerDay: Double): List<ExternalWorkout> {
        val c = client ?: return emptyList()
        if (!has(HealthPermission.getReadPermission(ExerciseSessionRecord::class))) return emptyList()
        val sessions = runCatching {
            allPages { token ->
                val page = c.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(since, Instant.now()),
                        pageToken = token,
                    )
                )
                page.records to page.pageToken
            }
        }.getOrElse { return emptyList() }
        val granted = granted()
        val canSteps = HealthPermission.getReadPermission(StepsRecord::class) in granted
        val canDistance = HealthPermission.getReadPermission(DistanceRecord::class) in granted
        val canHr = HealthPermission.getReadPermission(HeartRateRecord::class) in granted
        return sessions
            .filter { it.metadata.dataOrigin.packageName != context.packageName }
            .map { s ->
                val metrics = buildSet<AggregateMetric<*>> {
                    if (canSteps) add(StepsRecord.COUNT_TOTAL)
                    if (canDistance) add(DistanceRecord.DISTANCE_TOTAL)
                    if (canHr) add(HeartRateRecord.BPM_AVG)
                }
                val r = if (metrics.isEmpty()) null else runCatching {
                    c.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(s.startTime, s.endTime)))
                }.getOrNull()
                ExternalWorkout(
                    id = s.metadata.id,
                    app = appName(s.metadata.dataOrigin.packageName),
                    title = s.title,
                    type = s.exerciseType,
                    start = s.startTime,
                    end = s.endTime,
                    steps = r?.get(StepsRecord.COUNT_TOTAL)?.takeIf { it > 0 },
                    distanceM = r?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters?.takeIf { it > 0 },
                    kcal = activeKcal(c, s.startTime, s.endTime, bmrPerDay)?.takeIf { it > 0 },
                    avgHr = r?.get(HeartRateRecord.BPM_AVG)?.toInt(),
                )
            }
    }

    /** Total steps per day for the last [days] days, oldest first. */
    suspend fun stepsByDay(days: Int): List<Pair<LocalDate, Long>> {
        val c = client ?: return emptyList()
        if (!has(HealthPermission.getReadPermission(StepsRecord::class))) return emptyList()
        val today = LocalDate.now()
        val start = today.minusDays((days - 1).toLong()).atStartOfDay()
        val end = today.plusDays(1).atStartOfDay()
        return runCatching {
            val rows = c.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                    timeRangeSlicer = Period.ofDays(1),
                )
            ).associate { it.startTime.toLocalDate() to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L) }
            (0 until days).map { i -> today.minusDays((days - 1 - i).toLong()).let { d -> d to (rows[d] ?: 0L) } }
        }.getOrDefault(emptyList())
    }

    private fun appName(pkg: String): String = when (pkg) {
        "com.sec.android.app.shealth" -> "Samsung Health"
        "com.google.android.apps.fitness" -> "Google Fit"
        "com.google.android.apps.healthdata" -> "Health Connect"
        "com.fitbit.FitbitMobile" -> "Fitbit"
        "com.strava" -> "Strava"
        else -> runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("Health Connect")
    }

    /**
     * Active calories for a time window. Samsung Health often writes only *total* calories burned
     * (which includes your resting burn), not active calories. In that case the resting burn for the
     * window (from your BMR) is subtracted so the number means "calories from moving".
     */
    private suspend fun activeKcal(c: HealthConnectClient, start: Instant, end: Instant, bmrPerDay: Double): Double? {
        val granted = granted()
        val canActive = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted
        val canTotal = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted
        if (!canActive && !canTotal) return null
        val metrics = buildSet<AggregateMetric<*>> {
            if (canActive) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (canTotal) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
        }
        val r = runCatching { c.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(start, end))) }.getOrNull() ?: return null
        val active = if (canActive) r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories else null
        if (active != null && active > 0) return active
        val total = (if (canTotal) r[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories else null) ?: return active
        val resting = bmrPerDay * Duration.between(start, end).seconds / 86_400.0
        // If the total is well below the resting burn, the source only logged exercise calories: use it as-is.
        return if (total < resting * 0.5) total else (total - resting).coerceAtLeast(0.0)
    }

    suspend fun today(bmrPerDay: Double): Today? {
        val c = client ?: return null
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val now = Instant.now()
        val canSteps = has(HealthPermission.getReadPermission(StepsRecord::class))
        val steps = if (canSteps) runCatching {
            c.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(start, now)))[StepsRecord.COUNT_TOTAL]
        }.getOrNull() ?: 0L else 0L
        val kcal = activeKcal(c, start, now, bmrPerDay)
        if (!canSteps && kcal == null) return null
        return Today(steps = steps, activeKcal = kcal ?: 0.0)
    }

    /**
     * Latest heart-rate sample in the last few minutes. Samsung Health syncs watch data to Health
     * Connect in batches, so during a workout this can lag behind the watch by a few minutes.
     */
    suspend fun latestHeartRate(withinMinutes: Long = 10): Int? {
        val c = client ?: return null
        if (!has(HealthPermission.getReadPermission(HeartRateRecord::class))) return null
        return runCatching {
            val now = Instant.now()
            val res = c.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minus(withinMinutes, ChronoUnit.MINUTES), now),
                )
            )
            res.records.flatMap { it.samples }.maxByOrNull { it.time }?.beatsPerMinute?.toInt()
        }.getOrNull()
    }

    data class SessionStats(val avgHr: Int?, val activeKcal: Double?)

    suspend fun sessionStats(start: Instant, end: Instant, bmrPerDay: Double): SessionStats {
        val c = client ?: return SessionStats(null, null)
        val avgHr = if (has(HealthPermission.getReadPermission(HeartRateRecord::class))) runCatching {
            c.aggregate(AggregateRequest(setOf(HeartRateRecord.BPM_AVG), TimeRangeFilter.between(start, end)))[HeartRateRecord.BPM_AVG]?.toInt()
        }.getOrNull() else null
        return SessionStats(avgHr, activeKcal(c, start, end, bmrPerDay)?.takeIf { it > 0 })
    }

    /**
     * Most recent weight from another app (e.g. a Samsung Health scale entry), last 60 days. Agni's own
     * records are skipped, because those weigh-ins are already in the database, or were deleted there.
     */
    suspend fun latestWeight(): Pair<LocalDate, Double>? {
        val c = client ?: return null
        if (!has(HealthPermission.getReadPermission(WeightRecord::class))) return null
        return runCatching {
            val now = Instant.now()
            val res = c.readRecords(
                ReadRecordsRequest(
                    recordType = WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minus(60, ChronoUnit.DAYS), now),
                    ascendingOrder = false,
                )
            )
            val ignored = ignoredWeights()
            res.records.firstOrNull { it.metadata.dataOrigin.packageName != context.packageName && it.metadata.id !in ignored }
                ?.let { it.time.atZone(ZoneId.systemDefault()).toLocalDate() to it.weight.inKilograms }
        }.getOrNull()
    }

    /**
     * Takes back a weigh-in you deleted. Agni's own record is removed from Health Connect. Another app's
     * record stays there (only that app may delete it), and is remembered so it isn't imported again.
     */
    suspend fun forgetWeight(day: LocalDate, kg: Double) {
        val c = client ?: return
        if (!has(HealthPermission.getReadPermission(WeightRecord::class))) return
        runCatching {
            val zone = ZoneId.systemDefault()
            val same = c.readRecords(
                ReadRecordsRequest(
                    recordType = WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(
                        day.atStartOfDay(zone).toInstant(),
                        day.plusDays(1).atStartOfDay(zone).toInstant(),
                    ),
                )
            ).records.filter { abs(it.weight.inKilograms - kg) < 0.05 }
            val (own, others) = same.partition { it.metadata.dataOrigin.packageName == context.packageName }
            if (others.isNotEmpty()) {
                prefs.edit().putStringSet(IGNORED_WEIGHTS, ignoredWeights() + others.map { it.metadata.id }).apply()
            }
            if (own.isNotEmpty() && has(HealthPermission.getWritePermission(WeightRecord::class))) {
                c.deleteRecords(WeightRecord::class, own.map { it.metadata.id }, emptyList())
            }
        }
    }

    private val prefs get() = context.getSharedPreferences("health", Context.MODE_PRIVATE)

    private fun ignoredWeights(): Set<String> = prefs.getStringSet(IGNORED_WEIGHTS, null).orEmpty()

    suspend fun writeWorkout(sessionId: Long, title: String, start: Instant, end: Instant, cardioOnly: Boolean): Boolean {
        val c = client ?: return false
        if (!has(HealthPermission.getWritePermission(ExerciseSessionRecord::class))) return false
        return runCatching {
            c.insertRecords(
                listOf(
                    ExerciseSessionRecord(
                        startTime = start,
                        startZoneOffset = offset(start),
                        endTime = end,
                        endZoneOffset = offset(end),
                        exerciseType = if (cardioOnly) ExerciseSessionRecord.EXERCISE_TYPE_WALKING
                        else ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                        title = title,
                        metadata = Metadata.manualEntry(clientRecordId = "agni-workout-$sessionId", clientRecordVersion = 1),
                    )
                )
            )
            true
        }.getOrDefault(false)
    }

    suspend fun deleteWorkout(sessionId: Long) {
        val c = client ?: return
        if (!has(HealthPermission.getWritePermission(ExerciseSessionRecord::class))) return
        runCatching { c.deleteRecords(ExerciseSessionRecord::class, emptyList(), listOf("agni-workout-$sessionId")) }
    }

    suspend fun writeNutrition(log: FoodLog): Boolean {
        val c = client ?: return false
        if (!has(HealthPermission.getWritePermission(NutritionRecord::class))) return false
        return runCatching {
            val start = MealTime.of(log.day, log.meal, log.loggedAt, ZoneId.systemDefault())
            val end = start.plusSeconds(1) // a meal just logged must not end in the future
            c.insertRecords(
                listOf(
                    NutritionRecord(
                        startTime = start,
                        startZoneOffset = offset(start),
                        endTime = end,
                        endZoneOffset = offset(end),
                        name = log.name,
                        mealType = mealType(log.meal),
                        energy = Energy.kilocalories(log.kcal),
                        protein = Mass.grams(log.protein),
                        totalCarbohydrate = Mass.grams(log.carbs),
                        totalFat = Mass.grams(log.fat),
                        metadata = Metadata.manualEntry(
                            clientRecordId = "agni-food-${log.id}",
                            clientRecordVersion = System.currentTimeMillis(),
                        ),
                    )
                )
            )
            true
        }.getOrDefault(false)
    }

    suspend fun deleteNutrition(logId: Long) {
        val c = client ?: return
        if (!has(HealthPermission.getWritePermission(NutritionRecord::class))) return
        runCatching {
            c.deleteRecords(NutritionRecord::class, emptyList(), listOf("agni-food-$logId"))
        }
    }

    suspend fun writeWeight(kg: Double): Boolean {
        val c = client ?: return false
        if (!has(HealthPermission.getWritePermission(WeightRecord::class))) return false
        return runCatching {
            val now = Instant.now()
            c.insertRecords(listOf(WeightRecord(time = now, zoneOffset = offset(now), weight = Mass.kilograms(kg), metadata = Metadata.manualEntry())))
            true
        }.getOrDefault(false)
    }

    private fun offset(t: Instant): ZoneOffset = ZoneId.systemDefault().rules.getOffset(t)

    private companion object {
        const val IGNORED_WEIGHTS = "ignored_weights"
    }

    private fun mealType(m: Meal) = when (m) {
        Meal.BREAKFAST -> MealType.MEAL_TYPE_BREAKFAST
        Meal.LUNCH -> MealType.MEAL_TYPE_LUNCH
        Meal.SNACKS -> MealType.MEAL_TYPE_SNACK
        Meal.DINNER -> MealType.MEAL_TYPE_DINNER
    }
}

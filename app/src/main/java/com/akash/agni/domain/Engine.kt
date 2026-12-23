package com.akash.agni.domain

import androidx.room.withTransaction
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.DayRecord
import com.akash.agni.data.FoodLog
import com.akash.agni.data.GoalType
import com.akash.agni.data.Measurement
import com.akash.agni.data.Plan
import com.akash.agni.data.Reward
import com.akash.agni.data.Settings
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.Workout
import com.akash.agni.data.WorkoutSession
import com.akash.agni.data.XpEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlin.math.roundToInt

object Targets {
    fun bmr(s: Settings, weightKg: Double) =
        10 * weightKg + 6.25 * s.heightCm - 5 * s.age + if (s.male) 5 else -161

    /** Daily calorie target: maintenance minus the chosen deficit, never below a safe floor. */
    fun dailyKcal(s: Settings, weightKg: Double): Int {
        if (s.targetOverride > 0) return DayRules.fixedTarget(s.targetOverride, s.male)
        val maintenance = bmr(s, weightKg) * s.activity
        val floor = DayRules.floorKcal(s.male)
        return ((maintenance - s.deficit).coerceAtLeast(floor.toDouble()) / 10).roundToInt() * 10
    }

    fun maintenance(s: Settings, weightKg: Double) = (bmr(s, weightKg) * s.activity).roundToInt()
}

data class LevelInfo(val level: Int, val name: String, val totalXp: Int, val levelStartXp: Int, val nextLevelXp: Int) {
    val progress get() = ((totalXp - levelStartXp).toFloat() / (nextLevelXp - levelStartXp)).coerceIn(0f, 1f)
    val toNext get() = nextLevelXp - totalXp
}

object Levels {
    private val names = listOf("Spark", "Kindling", "Steady Burner", "Furnace", "Forge", "Iron Will", "Summit", "Ascended")
    /** Level n starts at 50·n·(n−1) XP: 0, 100, 300, 600, 1000, 1500… */
    fun start(n: Int) = 50 * n * (n - 1)
    fun of(xp: Int): LevelInfo {
        var n = 1
        while (start(n + 1) <= xp) n++
        return LevelInfo(n, names[(n - 1).coerceAtMost(names.lastIndex)], xp, start(n), start(n + 1))
    }
}

data class RewardProgress(val reward: Reward, val current: Double) {
    val fraction get() = (current / reward.target).coerceIn(0.0, 1.0).toFloat()
    val reached get() = current >= reward.target
}

data class Snapshot(
    val settings: Settings,
    val today: LocalDate,
    val currentWeight: Double,
    val target: Int,
    val maintenance: Int,
    val todayLogs: List<FoodLog>,
    val eaten: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    /** Calories saved (or overspent, if negative) on earlier days of this week. */
    val bank: Int,
    val todaysWorkout: Workout?,
    val workoutDoneToday: Boolean,
    val sessionsThisWeek: Int,
    val streak: Int,
    val freezes: Int,
    val history: List<DayStatus>,
    val level: LevelInfo,
    val measurements: List<Measurement>,
    val rewards: List<RewardProgress>,
    val workoutsDone: Int,
    /** Calories from today's workouts (Agni and watch), as a floor for "Burned". */
    val todayWorkoutKcal: Double = 0.0,
    /** Days on which the streak reached a multiple of 7. */
    val milestones: List<Milestone> = emptyList(),
) {
    val left get() = target - eaten.roundToInt()
    val treatProgress get() = (bank.toFloat() / settings.treatKcal).coerceIn(0f, 1f)
}

/**
 * Turns raw logs into the numbers the app shows: calorie target, weekly bank, streak with freezes,
 * XP level and reward progress. Everything is derived, so editing a past log fixes history. A finished
 * day is judged with its [DayRecord], so a new target or plan does not rewrite it.
 */
class Engine(
    private val db: AgniDatabase,
    private val settingsStore: SettingsStore,
    private val clock: Today = Today(),
) {
    private val recordLock = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun snapshot(): Flow<Snapshot> = combine(settingsStore.settings, clock.date, ::Pair).flatMapLatest { (s, today) ->
        val from = minOf(s.startDay, today.toEpochDay() - 6)
        val to = today.toEpochDay()
        val totals = combine(db.xp().total(), db.rewards().all(), ::Pair)
        combine(
            db.foodLogs().forRange(from, to),
            db.workouts().sessions(from, to),
            db.measurements().all(),
            db.dayRecords().all(),
            totals,
        ) { logs, sessions, measurements, records, (xp, rewards) ->
            build(s, today, logs, sessions, measurements, records, xp, rewards)
        }
    }

    private fun build(
        s: Settings,
        today: LocalDate,
        logs: List<FoodLog>,
        sessions: List<WorkoutSession>,
        measurements: List<Measurement>,
        records: List<DayRecord>,
        xp: Int,
        rewards: List<Reward>,
    ): Snapshot {
        val weight = latestWeight(s, measurements)
        val target = Targets.dailyKcal(s, weight)
        val byDay = logs.groupBy { it.day }
        val recordByDay = records.associateBy { it.day }
        val sessionDays = sessions.filter { it.completed }.map { it.day }.toSet()
        val todayEpoch = today.toEpochDay()
        val todayLogs = byDay[todayEpoch].orEmpty()

        fun targetOf(d: Long) = recordByDay[d]?.takeIf { d < todayEpoch }?.target ?: target
        fun meals(d: Long) = byDay[d].orEmpty().map { it.meal }.distinct().size
        fun kcal(d: Long) = byDay[d].orEmpty().sumOf { it.kcal }

        // Weekly bank: Monday..yesterday.
        val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong()).toEpochDay()
        var bank = 0
        for (d in maxOf(weekStart, s.startDay) until todayEpoch) bank += DayRules.bankDelta(targetOf(d), meals(d), kcal(d))

        val days = (s.startDay..todayEpoch).map { d ->
            val record = recordByDay[d]
            val changes = if (d < todayEpoch && record != null) mapOf(d to record.planValue) else s.planOverrides
            val plan = Plan.forDate(LocalDate.ofEpochDay(d), changes)
            val hasSession = d in sessionDays
            DayFacts(
                day = d,
                target = targetOf(d),
                kcal = kcal(d),
                meals = meals(d),
                anyLog = d in byDay || hasSession,
                oldRuleItems = if (d < s.rulesFromDay) byDay[d].orEmpty().size else null,
                trained = DayRules.trained(
                    restDay = plan == null,
                    walkDay = plan?.id == Plan.inclineWalk.id || plan?.id == Plan.longWalk.id,
                    hasSession = hasSession,
                    stepsMet = record?.stepsMet,
                ),
            )
        }
        val streak = DayRules.streak(days, todayEpoch)

        val waists = measurements.mapNotNull { it.waistIn }
        val weights = measurements.mapNotNull { it.weightKg }
        val workoutsDone = sessions.count { it.completed }
        val rewardProgress = rewards.map { r ->
            val current = when (r.goalType) {
                GoalType.WAIST_DOWN_IN -> if (waists.size >= 2) waists.first() - waists.last() else 0.0
                GoalType.WEIGHT_DOWN_KG -> s.startWeightKg - (weights.lastOrNull() ?: s.startWeightKg)
                GoalType.STREAK_DAYS -> streak.streak.toDouble()
                GoalType.WORKOUTS -> workoutsDone.toDouble()
            }
            RewardProgress(r, current.coerceAtLeast(0.0))
        }

        return Snapshot(
            settings = s,
            today = today,
            currentWeight = weight,
            target = target,
            maintenance = Targets.maintenance(s, weight),
            todayLogs = todayLogs,
            eaten = todayLogs.sumOf { it.kcal },
            protein = todayLogs.sumOf { it.protein },
            carbs = todayLogs.sumOf { it.carbs },
            fat = todayLogs.sumOf { it.fat },
            bank = bank,
            todaysWorkout = Plan.forDate(today, s.planOverrides),
            workoutDoneToday = todayEpoch in sessionDays,
            sessionsThisWeek = sessions.count { it.completed && it.day >= weekStart },
            streak = streak.streak,
            freezes = streak.freezes,
            history = streak.history.takeLast(28),
            level = Levels.of(xp),
            measurements = measurements,
            rewards = rewardProgress,
            workoutsDone = workoutsDone,
            todayWorkoutKcal = sessions.filter { it.day == todayEpoch }.sumOf { it.kcal ?: 0.0 },
            milestones = streak.milestones,
        )
    }

    private fun latestWeight(s: Settings, measurements: List<Measurement>) =
        measurements.lastOrNull { it.weightKg != null }?.weightKg ?: s.startWeightKg

    /** Keeps the day records current for as long as the app runs. Never returns. */
    suspend fun keepRecords() {
        combine(clock.date, settingsStore.settings, db.measurements().all()) { _, _, _ -> }.collect { closeDays() }
    }

    /**
     * Writes the record of today, and of every finished day that has none. A finished day without a
     * record gets the target of the record before it; before the first record, today's target.
     */
    suspend fun closeDays(): Unit = recordLock.withLock {
        val s = settingsStore.settings.first()
        val today = clock.now()
        val todayEpoch = today.toEpochDay()
        val current = Targets.dailyKcal(s, currentWeightKg())
        db.withTransaction {
            val dao = db.dayRecords()
            val stored = dao.allOnce().associateBy { it.day }
            var target: Int? = null
            for (d in s.startDay until todayEpoch) {
                val record = stored[d]
                if (record != null) {
                    target = record.target
                } else {
                    dao.put(DayRecord(d, target ?: current, planValue(LocalDate.ofEpochDay(d), s)))
                }
            }
            val now = DayRecord(todayEpoch, current, planValue(today, s), stored[todayEpoch]?.stepsMet)
            // Only real changes are written: every write makes the screens compute again.
            if (now != stored[todayEpoch]) dao.put(now)
        }
    }

    private fun planValue(date: LocalDate, s: Settings) = Plan.valueOf(Plan.forDate(date, s.planOverrides))

    /** Stores whether the step goal was met, for the days whose steps are known. */
    suspend fun recordSteps(steps: List<Pair<LocalDate, Long>>) {
        closeDays()
        val goal = settingsStore.settings.first().stepGoal
        val today = clock.now().toEpochDay()
        for ((date, count) in steps) {
            val record = db.dayRecords().byDay(date.toEpochDay()) ?: continue
            val met = DayRules.stepsMet(record.stepsMet, count, goal, today - record.day)
            if (met != record.stepsMet) db.dayRecords().put(record.copy(stepsMet = met))
        }
    }

    /**
     * Grants XP for what the snapshot shows, and what was missed in the last 14 days while the app
     * was closed. Safe to call repeatedly: each award is unique per day (or per week / per streak
     * milestone), so the database ignores duplicates.
     */
    suspend fun syncAwards(snap: Snapshot, steps: Long?, hasJournal: Boolean) {
        if (steps != null) recordSteps(listOf(snap.today to steps)) else closeDays()
        val day = snap.today.toEpochDay()
        val xp = db.xp()
        suspend fun give(type: String, amount: Int, onDay: Long = day) = xp.award(XpEvent(day = onDay, type = type, xp = amount))

        if (snap.todayLogs.size >= 3) give("log_food", 10)
        if (snap.protein >= snap.settings.proteinTarget) give("protein", 10)
        if (steps != null && steps >= snap.settings.stepGoal) give("steps", 10)
        if (hasJournal) give("journal", 5)

        val from = maxOf(snap.settings.startDay, day - MISSED_XP_DAYS)
        db.foodLogs().forRangeOnce(from, day - 1).groupBy { it.day }.forEach { (d, logs) ->
            if (logs.size >= 3) give("log_food", 10, d)
            if (logs.sumOf { it.protein } >= snap.settings.proteinTarget) give("protein", 10, d)
        }
        db.dayRecords().allOnce().filter { it.day in from until day && it.stepsMet == true }
            .forEach { give("steps", 10, it.day) }
        // A finished day's calorie result is final.
        snap.history.filter { it.onTrack && it.day.toEpochDay() in from until day }
            .forEach { give("on_track", 20, it.day.toEpochDay()) }
        snap.milestones.filter { it.day in from..day }.forEach { m ->
            val type = "streak_${m.streak}"
            // Once per run of days, also when an older version paid it on a later day.
            if (xp.daysOf(type).none { it in m.runStart..m.end }) give(type, 50, m.day)
        }

        snap.rewards.filter { it.reached && it.reward.unlockedDay == null }.forEach {
            db.rewards().update(it.reward.copy(unlockedDay = day))
            give("reward_${it.reward.id}", 50, 0)
        }
    }

    suspend fun awardWorkout(day: Long, workout: Workout) =
        db.xp().award(XpEvent(day = day, type = "workout", xp = workout.xp))

    /** Resting burn per day for the latest weight; used to turn "total" calories into "active" ones. */
    suspend fun currentWeightKg(): Double =
        latestWeight(settingsStore.settings.first(), db.measurements().all().first())

    suspend fun currentBmr(): Double = Targets.bmr(settingsStore.settings.first(), currentWeightKg())

    suspend fun awardMeasurement(day: LocalDate) {
        val weekStart = day.minusDays((day.dayOfWeek.value - 1).toLong()).toEpochDay()
        db.xp().award(XpEvent(day = weekStart, type = "measure", xp = 20))
    }

    private companion object {
        const val MISSED_XP_DAYS = 14
    }
}

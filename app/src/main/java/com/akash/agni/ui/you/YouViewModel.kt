package com.akash.agni.ui.you

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.AppContainer
import com.akash.agni.coach.FitWorkout
import com.akash.agni.coach.isStrength
import com.akash.agni.data.DayKind
import com.akash.agni.data.DayRecord
import com.akash.agni.data.Exercises
import com.akash.agni.data.FoodLog
import com.akash.agni.data.GoalType
import com.akash.agni.data.JournalEntry
import com.akash.agni.data.LengthUnit
import com.akash.agni.data.Measurement
import com.akash.agni.data.Plan
import com.akash.agni.data.Reward
import com.akash.agni.data.SetLog
import com.akash.agni.data.Settings
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.WorkoutSession
import com.akash.agni.data.length
import com.akash.agni.data.weight
import com.akash.agni.domain.ActivityImporter
import com.akash.agni.domain.DayRules
import com.akash.agni.domain.LiftSet
import com.akash.agni.domain.Review
import com.akash.agni.domain.ReviewDay
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.WeeklyReview
import com.akash.agni.domain.WeightTrend
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** What the review sheet shows, ready to read. */
data class ReviewText(val review: Review, val weightTrend: String?, val waist: String?, val bestLift: String?)

/** Everything the You screen shows. */
data class YouState(
    val today: LocalDate,
    val settings: Settings,
    val startDay: LocalDate,
    val info: (LocalDate) -> DayInfo,
    /** Finished workouts per day, for the month count. */
    val workoutDays: List<Long>,
    val measurements: List<Measurement>,
    val lifts: List<Lift>,
    val snapshot: Snapshot,
    val journal: JournalEntry?,
    val notes: List<JournalEntry>,
    val review: ReviewText?,
) {
    fun workoutsIn(month: YearMonth) = workoutDays.count { YearMonth.from(LocalDate.ofEpochDay(it)) == month }
}

/** A goal value in your unit: kg or lb, inches or cm, or a plain count. */
fun Settings.goalAmount(type: GoalType, stored: Double): String = when (type) {
    GoalType.WAIST_DOWN_IN -> length(stored)
    GoalType.WEIGHT_DOWN_KG -> weight(stored)
    else -> stored.toInt().toString()
}

/** The kind of a finished workout: its own, or what the watch says it was. */
fun sessionKind(s: WorkoutSession, planned: DayKind): DayKind {
    Plan.byId[s.workoutId]?.let { return it.dayKind }
    val strength = s.imported && s.exerciseType in ActivityImporter.strengthTypes
    return if (strength && planned != DayKind.REST && planned != DayKind.WALK) planned else DayKind.WALK
}

private val mainLifts: List<String> by lazy {
    listOf(Plan.lowerCore, Plan.upperConditioning, Plan.fullBody)
        .flatMap { w -> FitWorkout.bigMoves(w) }
        .flatMap { listOf(it.exerciseId) + it.swaps }
        .distinct()
}

private data class History(
    val sessions: List<WorkoutSession>,
    val sets: List<SetLog>,
    val records: List<DayRecord>,
    val logs: List<FoodLog>,
)

class YouViewModel(private val c: AppContainer, private val prefs: SharedPreferences) : ViewModel() {
    private val steps = MutableStateFlow<Map<LocalDate, Long>>(emptyMap())

    private val _reviewSeen = MutableStateFlow(prefs.getLong(SEEN, -1).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay))
    val reviewSeen = _reviewSeen.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = c.today.date.flatMapLatest { today ->
        val week = WeeklyReview.lastWeek(today)
        val history = combine(
            c.db.workouts().sessions(0, today.toEpochDay()),
            c.db.workouts().sets(0, Long.MAX_VALUE),
            c.db.dayRecords().all(),
            c.db.foodLogs().forRange(week.start.toEpochDay(), week.endInclusive.toEpochDay()),
            ::History,
        )
        val journal = combine(c.db.journal().forDay(today.toEpochDay()), c.db.journal().recent(), ::Pair)
        combine(c.engine.snapshot(), history, journal, steps) { snap, h, (entry, recent), st ->
            build(today, snap, h, entry, recent.filter { it.day != today.toEpochDay() && it.text.isNotBlank() }, st)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() = viewModelScope.launch { steps.value = c.health.stepsByDay(15).toMap() }

    fun seeReview(today: LocalDate) {
        prefs.edit().putLong(SEEN, today.toEpochDay()).apply()
        _reviewSeen.value = today
    }

    private fun build(
        today: LocalDate,
        snap: Snapshot,
        h: History,
        journal: JournalEntry?,
        notes: List<JournalEntry>,
        steps: Map<LocalDate, Long>,
    ): YouState {
        val s = snap.settings
        val startDay = LocalDate.ofEpochDay(s.startDay)
        val records = h.records.associateBy { it.day }
        val done = h.sessions.filter { it.completed }
        val byDay = done.groupBy { it.day }

        fun planOf(date: LocalDate) = records[date.toEpochDay()]?.takeIf { date < today }
            ?.let { Plan.forDate(date, mapOf(it.day to it.planValue)) }
            ?: Plan.forDate(date, s.planOverrides)

        val info = { date: LocalDate ->
            val planned = planOf(date)?.dayKind ?: DayKind.REST
            val session = byDay[date.toEpochDay()]?.let { list ->
                // A strength session says more about the day than an evening walk.
                list.map { sessionKind(it, planned) }.minBy { if (it == DayKind.WALK) 1 else 0 }
            }
            DayInfo(planned, session, records[date.toEpochDay()]?.stepsMet == true)
        }

        val liftSets = h.sets.map { LiftSet(it.exerciseId, it.day, it.setIndex, it.reps, it.weightKg) }
        val name = { id: String -> Exercises.byId[id]?.name ?: id }
        return YouState(
            today = today,
            settings = s,
            startDay = startDay,
            info = info,
            workoutDays = done.map { it.day },
            measurements = snap.measurements,
            lifts = strengthProgress(liftSets, mainLifts, name, s::weight),
            snapshot = snap,
            journal = journal,
            notes = notes.take(5),
            review = review(today, snap, h, liftSets, ::planOf, steps),
        )
    }

    private fun review(
        today: LocalDate,
        snap: Snapshot,
        h: History,
        liftSets: List<LiftSet>,
        planOf: (LocalDate) -> com.akash.agni.data.Workout?,
        steps: Map<LocalDate, Long>,
    ): ReviewText? {
        val s = snap.settings
        val week = WeeklyReview.lastWeek(today)
        val records = h.records.associateBy { it.day }
        val logs = h.logs.groupBy { it.day }
        val first = maxOf(week.start, LocalDate.ofEpochDay(s.startDay))
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= week.endInclusive }.map { date ->
            val d = date.toEpochDay()
            val plan = planOf(date)
            val sessions = h.sessions.filter { it.day == d && it.completed }
            val food = logs[d].orEmpty()
            val walkDay = plan?.id == Plan.inclineWalk.id || plan?.id == Plan.longWalk.id
            ReviewDay(
                date = date,
                kcal = food.sumOf { it.kcal },
                protein = food.sumOf { it.protein },
                meals = food.map { it.meal }.distinct().size,
                target = records[d]?.target ?: snap.target,
                planned = plan != null,
                strengthPlanned = plan?.isStrength == true,
                done = sessions.isNotEmpty() || (walkDay && records[d]?.stepsMet == true),
                strengthDone = sessions.count {
                    Plan.byId[it.workoutId]?.isStrength == true || (it.imported && it.exerciseType in ActivityImporter.strengthTypes)
                },
                steps = steps[date],
            )
        }.toList()

        val weighIns = snap.measurements.mapNotNull { m -> m.weightKg?.let { m.day to it } }
        val end = week.endInclusive.toEpochDay()
        val trend = WeightTrend.of(weighIns, end)
        val review = WeeklyReview.of(days, s.proteinTarget, s.stepGoal, DayRules.floorKcal(s.male), trend) ?: return null

        val waists = snap.measurements.filter { it.day <= end }.mapNotNull { m -> m.waistIn?.let { m.day to it } }
        val best = WeeklyReview.bestLift(liftSets, week.start.toEpochDay(), end)
        return ReviewText(
            review,
            weightTrend = trend?.let {
                val amount = s.weight(kotlin.math.abs(it.lossPerWeekKg))
                when {
                    it.plateau -> "Weight is holding steady."
                    it.lossPerWeekKg > 0 -> "Weight trend: $amount down a week."
                    else -> "Weight trend: $amount up a week."
                }
            },
            waist = measure("Waist", waists, s::length)?.let { "${it.detail}. Now ${it.value}." },
            bestLift = best?.let { "${Exercises.byId[it.exerciseId]?.name ?: it.exerciseId}, ${s.weight(it.weightKg)} × ${it.reps}" },
        )
    }

    // ---------- Changes ----------

    /** The check-in remembers the units you last used. */
    fun setUnits(w: WeightUnit, l: LengthUnit) = viewModelScope.launch {
        c.settings.update { it.copy(weightUnit = w, lengthUnit = l) }
    }

    /** Values arrive already converted to kg and inches. */
    fun log(weight: Double?, waist: Double?, hips: Double?, thigh: Double?) = viewModelScope.launch {
        if (weight == null && waist == null && hips == null && thigh == null) return@launch
        val date = c.today.now()
        c.db.measurements().insert(Measurement(day = date.toEpochDay(), weightKg = weight, waistIn = waist, hipsIn = hips, thighIn = thigh))
        if (weight != null) c.health.writeWeight(weight)
        c.engine.awardMeasurement(date)
    }

    fun delete(m: Measurement) = viewModelScope.launch {
        c.db.measurements().delete(m)
        m.weightKg?.let { c.health.forgetWeight(LocalDate.ofEpochDay(m.day), it) }
    }

    fun saveJournal(day: LocalDate, text: String, energy: Int, sleep: Double?) = viewModelScope.launch {
        c.db.journal().upsert(JournalEntry(day = day.toEpochDay(), text = text, energy = energy, sleepHours = sleep))
    }

    fun save(reward: Reward) = viewModelScope.launch {
        if (reward.id == 0L) c.db.rewards().insert(reward) else c.db.rewards().update(reward)
    }

    fun delete(reward: Reward) = viewModelScope.launch { c.db.rewards().delete(reward) }

    private companion object {
        const val SEEN = "seen"
    }
}

package com.akash.agni.ui.week

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.AppContainer
import com.akash.agni.coach.UsualTime
import com.akash.agni.data.Plan
import com.akash.agni.data.WorkoutSession
import com.akash.agni.data.weight
import com.akash.agni.domain.pastSessions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Everything the Week screen shows. */
data class WeekState(
    val today: LocalDate,
    val days: List<DayRow>,
    val planLine: String,
    val history: List<HistoryItem>,
    val steps: List<Pair<LocalDate, Long>>,
    val stepGoal: Int,
)

class WeekViewModel(private val c: AppContainer) : ViewModel() {
    private val steps = MutableStateFlow<List<Pair<LocalDate, Long>>>(emptyList())
    private val weight = MutableStateFlow(80.0)
    val weightKg = weight

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = c.today.date.flatMapLatest { today ->
        val w = c.db.workouts()
        val from = today.toEpochDay() - UsualTime.WEEKS * 7
        val data = combine(w.sessions(from, today.toEpochDay()), w.recent(), w.sets(0, Long.MAX_VALUE), ::Triple)
        val plan = combine(c.settings.settings, c.settings.planStartDay, c.brain.plan, ::Triple)
        combine(data, plan, steps) { (sessions, recent, sets), (s, start, coach), st ->
            val zone = ZoneId.systemDefault()
            val planStart = LocalDate.ofEpochDay(start)
            val lastWeights = sets.filter { it.setIndex > 0 && it.weightKg > 0 }.associate { it.exerciseId to it.weightKg }
            val advised = coach.advice.workout?.takeIf { coach.date == today }?.let { coach.advice.planValue to it }
            WeekState(
                today = today,
                days = weekRows(
                    today, s.planOverrides, planStart, pastSessions(sessions, sets),
                    sessions.filter { it.day == today.toEpochDay() }, zone, advised,
                ) { id -> lastWeights[id]?.let(s::weight) },
                planLine = planLine(planStart, today),
                history = historyItems(recent, sets, zone, s::weight),
                steps = st,
                stepGoal = s.stepGoal,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pulls new watch workouts and the week's steps from Health Connect. */
    fun refresh() = viewModelScope.launch {
        weight.value = c.engine.currentWeightKg()
        c.importer.sync()
        steps.value = c.health.stepsByDay(7)
    }

    /**
     * Agni workouts are deleted everywhere (sets, Health Connect record). Imported ones are hidden instead,
     * so they stay in Samsung Health but won't come back here or count toward your streak.
     * Either way the day's workout XP goes if nothing else was done that day.
     */
    fun delete(session: WorkoutSession) = viewModelScope.launch {
        val w = c.db.workouts()
        if (session.imported) {
            w.hide(session.id)
        } else {
            w.deleteSets(session.id)
            w.deleteSession(session.id)
            c.health.deleteWorkout(session.id)
        }
        if (w.completedOn(session.day) == 0) c.db.xp().revoke(session.day, "workout")
    }

    /** The name the log dialog starts with: today's own activity, else badminton. */
    fun activityName(): String =
        state.value?.days?.firstOrNull()?.planned?.takeIf { it.id == Plan.activity.id }?.title ?: "Badminton"
}

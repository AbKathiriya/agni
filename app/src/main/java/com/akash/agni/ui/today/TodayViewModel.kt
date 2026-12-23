package com.akash.agni.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.AppContainer
import com.akash.agni.coach.UsualTime
import com.akash.agni.data.Measurement
import com.akash.agni.domain.Snapshot
import com.akash.agni.domain.Tip
import com.akash.agni.health.HealthConnectManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(private val c: AppContainer) : ViewModel() {

    private val snapshot: StateFlow<Snapshot?> = c.engine.snapshot()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val health = MutableStateFlow<HealthConnectManager.Today?>(null)
    private val connected = MutableStateFlow(true)
    private val tips = MutableStateFlow<List<Tip>>(emptyList())

    /** The day [health] was read, so yesterday's steps are never counted for today. */
    private var healthDay: LocalDate? = null
    private val refreshing = Mutex()

    private val history = c.today.date.flatMapLatest { day ->
        val to = day.toEpochDay()
        combine(c.db.workouts().sessions(to - UsualTime.WEEKS * 7, to), c.db.dayRecords().all(), ::Pair)
    }

    /** Null until the first data is read. */
    val state: StateFlow<TodayUi?> = combine(
        combine(c.brain.plan, snapshot.filterNotNull(), history, ::Triple),
        combine(c.workout.session, c.workout.finished, ::Pair),
        health, connected, tips,
    ) { (plan, snap, past), (session, finished), h, linked, t ->
        val today = healthDay == plan.date
        todayUi(
            TodayData(
                plan = plan, snap = snap, session = session, saveFailed = finished?.failed == true,
                sessions = past.first, records = past.second,
                steps = h?.steps?.takeIf { today }, burnedKcal = h?.activeKcal?.takeIf { today },
                tips = t, connected = linked,
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            val journal = c.today.date.flatMapLatest { day -> c.db.journal().forDay(day.toEpochDay()).map { day to it } }
            combine(snapshot.filterNotNull(), health, journal) { s, h, j -> Triple(s, h, j) }
                .collectLatest { (s, h, j) ->
                    delay(600) // let bursts of edits settle
                    val (journalDay, entry) = j
                    c.engine.syncAwards(
                        s,
                        steps = h?.steps?.takeIf { healthDay == s.today },
                        hasJournal = journalDay == s.today && entry?.text?.isNotBlank() == true,
                    )
                    tips.value = runCatching { c.coach.tips(s.settings, s) }.getOrDefault(emptyList())
                }
        }
        // A new day with the screen open: read the steps again.
        viewModelScope.launch { c.today.date.drop(1).collect { refresh() } }
    }

    fun refresh() = viewModelScope.launch {
        refreshing.withLock {
            val day = c.today.now()
            connected.value = c.health.status() == HealthConnectManager.Status.AVAILABLE && c.health.hasAll()
            val bmr = c.engine.currentBmr()
            healthDay = day
            health.value = c.health.today(bmr)
            importWeightFromHealth()
            c.importer.sync()
            // Watch data may have just arrived with the import; read the day's burn again.
            health.value = c.health.today(bmr) ?: health.value
            c.engine.recordSteps(c.health.stepsByDay(STEP_DAYS))
        }
    }

    fun saveWorkout() = c.workout.finish()
    fun discardWorkout() = c.workout.discard()
    fun retrySave() = c.workout.retrySave()

    /** Pulls a newer weigh-in (e.g. from a Samsung Health scale entry) into the progress log. */
    private suspend fun importWeightFromHealth() {
        val (day, kg) = c.health.latestWeight() ?: return
        val existing = c.db.measurements().all().first()
        if (existing.any { it.day == day.toEpochDay() && it.weightKg != null }) return
        if (existing.lastOrNull { it.weightKg != null }?.let { it.day > day.toEpochDay() } == true) return
        c.db.measurements().insert(Measurement(day = day.toEpochDay(), weightKg = kg))
    }

    private companion object {
        /** Today and the 14 days whose missed XP can still be paid. */
        const val STEP_DAYS = 15
    }
}

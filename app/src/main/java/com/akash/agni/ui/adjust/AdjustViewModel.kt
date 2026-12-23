package com.akash.agni.ui.adjust

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.AppContainer
import com.akash.agni.coach.Energy
import com.akash.agni.data.Plan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AdjustViewModel(private val c: AppContainer) : ViewModel() {
    private val choice = MutableStateFlow<Pair<Int, Energy>?>(null)

    /** Null until the first preview. The plan is watched so that a changed day shows at once. */
    val state: StateFlow<AdjustUi?> = combine(c.brain.plan, choice.filterNotNull(), ::Pair)
        .mapLatest { (plan, pick) ->
            val (minutes, energy) = pick
            adjustUi(plan.kind, minutes, energy, c.brain.preview(minutes, energy))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** For the name and the calories of a logged activity. */
    val weightKg = MutableStateFlow(0.0)

    val activityName: StateFlow<String> = c.brain.plan
        .mapLatest { p -> p.planned?.takeIf { it.id == Plan.activity.id }?.title ?: "Badminton" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "Badminton")

    init {
        viewModelScope.launch { choice.value = startChoice(c.brain.plan.first()) }
        viewModelScope.launch { weightKg.value = c.engine.currentWeightKg() }
    }

    fun minutes(value: Int) {
        choice.value = choice.value?.copy(first = value)
    }

    fun energy(value: Energy) {
        choice.value = choice.value?.copy(second = value)
    }

    /** Keeps the choice, so that Today, the alert and the watch show this workout too. */
    fun keep(ui: AdjustUi) = c.brain.adjust(ui.minutes, ui.energy)
}

package com.akash.agni.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.akash.agni.container
import com.akash.agni.data.Settings
import com.akash.agni.health.HealthConnectManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app.container

    /** Null until the stored values are read, so that no default shows as if it were yours. */
    val ui: StateFlow<SettingsUi?> = combine(c.settings.settings, c.db.measurements().all()) { s, measurements ->
        settingsUi(s, measurements.lastOrNull { it.weightKg != null }?.weightKg ?: s.startWeightKg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val healthState = MutableStateFlow<HealthRow?>(null)
    val health: StateFlow<HealthRow?> = healthState

    fun refreshHealth() {
        viewModelScope.launch {
            val state = when (c.health.status()) {
                HealthConnectManager.Status.AVAILABLE -> HealthState.AVAILABLE
                HealthConnectManager.Status.NEEDS_UPDATE -> HealthState.NEEDS_UPDATE
                HealthConnectManager.Status.UNAVAILABLE -> HealthState.UNAVAILABLE
            }
            val wanted = c.health.permissions
            healthState.value = healthRow(state, c.health.granted().count { it in wanted }, wanted.size)
        }
    }

    // The app's scope: a number still being edited is saved while this screen closes.
    fun update(change: (Settings) -> Settings) {
        c.scope.launch { c.settings.update(change) }
    }
}

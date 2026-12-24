package com.akash.agni.coach

import com.akash.agni.data.SettingsStore
import java.time.LocalDate

/**
 * Health Connect may refuse a read while the app is in the background, when an alert is worked out. So the last
 * night that was read is kept, and used for that date when a later read gives nothing.
 */
class RememberedSleep(private val settings: SettingsStore, private val read: suspend (LocalDate) -> Double?) {
    suspend fun hours(day: LocalDate): Double? {
        val fresh = read(day) ?: return settings.rememberedSleep(day.toEpochDay())
        settings.rememberSleep(day.toEpochDay(), fresh)
        return fresh
    }
}

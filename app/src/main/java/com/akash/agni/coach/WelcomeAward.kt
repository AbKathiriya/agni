package com.akash.agni.coach

import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.Plan
import com.akash.agni.data.SettingsStore
import com.akash.agni.data.XpEvent
import com.akash.agni.domain.pastSessions
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** Pays the welcome back bonus of [WelcomeBack] after a saved workout. Call it once the session is stored. */
class WelcomeAward(private val db: AgniDatabase, private val settings: SettingsStore) {
    /** The text to show when the bonus was paid now, else null. */
    suspend fun check(day: Long): String? {
        val last = db.xp().daysOf(TYPE).maxOrNull()?.let(LocalDate::ofEpochDay)
        val sessions = pastSessions(db.workouts().sessionsOnce(0, day), emptyList())
        val overrides = settings.settings.first().planOverrides
        val bonus = WelcomeBack.check(LocalDate.ofEpochDay(day), sessions, last) { Plan.forDate(it, overrides) } ?: return null
        val paid = db.xp().award(XpEvent(day = day, type = TYPE, xp = bonus.xp)) != -1L
        return bonus.text.takeIf { paid }
    }

    companion object {
        const val TYPE = "welcome_back"
    }
}

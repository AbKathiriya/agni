package com.akash.agni.domain

import androidx.room.withTransaction
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.PainReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

/**
 * What hurts now, by area (the ids in `Guide.pain`: knee, lower_back, ...). The coach avoids these areas
 * until you say that it is better; after a week it asks, instead of forgetting by itself.
 */
class PainLog(private val db: AgniDatabase, private val today: Today = Today()) {
    /** The open reports, oldest first: one for each area. */
    val active: Flow<List<PainReport>> = db.coach().activePain()
    val areas: Flow<Set<String>> = active.map { list -> list.mapTo(mutableSetOf()) { it.area } as Set<String> }.distinctUntilChanged()

    /** For each area, the report that the last [report] made. No entry if it found an older one. */
    private val made = ConcurrentHashMap<String, Long>()

    /** A second report for the same area keeps the first day, so that the week counts from the start. */
    suspend fun report(area: String, exerciseId: String?) {
        db.withTransaction {
            if (db.coach().activePainOnce().none { it.area == area }) {
                made[area] = db.coach().insertPain(PainReport(day = today.now().toEpochDay(), area = area, exerciseId = exerciseId))
            } else {
                made.remove(area)
            }
        }
    }

    /** "It was nothing": takes back what the last report of [area] added, and nothing older. */
    suspend fun undo(area: String) {
        made.remove(area)?.let { db.coach().deletePain(it) }
    }

    suspend fun clear(area: String) = db.coach().clearPain(area, today.now().toEpochDay())
}

package com.akash.agni.domain

import androidx.room.withTransaction
import com.akash.agni.data.AgniDatabase
import com.akash.agni.data.PainReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * What hurts now, by area (the ids in `Guide.pain`: knee, lower_back, ...). The coach avoids these areas
 * until you say that it is better; after a week it asks, instead of forgetting by itself.
 */
class PainLog(private val db: AgniDatabase, private val today: Today = Today()) {
    /** The open reports, oldest first: one for each area. */
    val active: Flow<List<PainReport>> = db.coach().activePain()
    val areas: Flow<Set<String>> = active.map { list -> list.mapTo(mutableSetOf()) { it.area } as Set<String> }.distinctUntilChanged()

    /** A second report for the same area keeps the first day, so that the week counts from the start. */
    suspend fun report(area: String, exerciseId: String?) {
        db.withTransaction {
            if (db.coach().activePainOnce().none { it.area == area }) {
                db.coach().insertPain(PainReport(day = today.now().toEpochDay(), area = area, exerciseId = exerciseId))
            }
        }
    }

    suspend fun clear(area: String) = db.coach().clearPain(area, today.now().toEpochDay())
}

package com.akash.agni.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * What hurts now, by area (the ids in `Guide.pain`: knee, lower_back, ...). The coach avoids these areas
 * until you say that it is better.
 */
class PainLog {
    private val current = MutableStateFlow<Set<String>>(emptySet())
    val areas: Flow<Set<String>> = current

    suspend fun report(area: String, exerciseId: String?) = current.update { it + area }
    suspend fun clear(area: String) = current.update { it - area }
}

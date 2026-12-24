package com.akash.agni.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The one source of "what day is it". A date read once goes stale when the app stays in memory
 * overnight, and food then lands on yesterday. The app calls [now] at midnight, on a time or
 * time-zone change and when it comes to the foreground.
 */
class Today(private val clock: () -> LocalDate = { LocalDate.now() }) {
    private val state = MutableStateFlow(clock())
    val date: StateFlow<LocalDate> = state.asStateFlow()

    /** Reads the clock, tells the collectors of [date] if the day changed, and returns the day. */
    fun now(): LocalDate = clock().also { state.value = it }

    /** Runs until cancelled. */
    suspend fun followMidnight() {
        while (true) {
            // Short steps: a delay does not run while the phone sleeps, and the clock can be changed.
            delay(millisUntilMidnight(ZonedDateTime.now()).coerceIn(1, 60_000))
            now()
        }
    }
}

fun millisUntilMidnight(now: ZonedDateTime): Long =
    Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis()

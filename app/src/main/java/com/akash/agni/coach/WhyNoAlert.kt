package com.akash.agni.coach

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "6:40 pm". */
fun clock(t: java.time.LocalTime): String = t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)).lowercase(Locale.US)

/** The honest answer to "Why did I get no alert?", from the same facts that the planner uses. */
object WhyNoAlert {
    fun answer(c: AlertContext, permitted: Boolean, next: PlannedAlert?, zone: ZoneId): String {
        val today = gymDay(c.now, zone)
        val mine = c.log.filter { gymDay(it.at, zone) == today }
        val ignored = AlertPlanner.ignoredDays(c.log, c.workoutDays, today, zone)
        val cap = if (ignored >= AlertPlanner.QUIETER_AFTER) 1 else c.settings.maxPerDay
        return when {
            !c.settings.enabled -> "Gym alerts are off."
            !permitted -> "Notifications are off for Agni. Allow them to get alerts."
            c.workoutRunning -> "A workout is running."
            today in c.workoutDays -> "You already trained today."
            c.advice.workout == null ->
                if (c.advice.kind == AdviceKind.PAIN) "Today is for rest, because something hurts." else "Today is a rest day."
            mine.any { it.response != AlertResponse.NONE && it.response != AlertResponse.TAPPED } ->
                "You already answered today's alert."
            next != null -> "The next alert is at ${at(next.at, zone)}."
            ignored >= AlertPlanner.STOP_AFTER ->
                "Alerts are paused, because ${AlertPlanner.STOP_AFTER} days of them got no answer. " +
                    "Set your own time below, or start a workout."
            mine.size >= cap ->
                if (cap == 1) "One alert was sent today. After a few days with no answer there is one a day."
                else "Today's $cap alerts were sent."
            else -> "Today's alert time has passed, or it is in your quiet hours."
        }
    }

    private fun at(t: Instant, zone: ZoneId) = clock(t.atZone(zone).toLocalTime())
}

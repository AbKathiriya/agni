package com.akash.agni.coach

import com.akash.agni.data.Plan
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** OTHER is any other alert of the app (meal, weigh-in): it uses up the daily limit too. */
enum class AlertKind { GYM_SOON, LAST_CALL, WELCOME_BACK, ASK_TIME, OTHER }

enum class AlertAction(val label: String) { START("Start"), SHORT("20 min"), TOMORROW("Tomorrow"), PICK_TIME("Pick a time") }

/** What you did with an alert. TAPPED = opened it without using a button. NONE = ignored (so far). */
enum class AlertResponse { NONE, TAPPED, START, SHORT, TOMORROW }

/** One line of the alert log. */
data class SentAlert(val at: Instant, val kind: AlertKind, val response: AlertResponse = AlertResponse.NONE)

data class AlertSettings(
    val enabled: Boolean = true,
    val quietFrom: LocalTime = LocalTime.of(21, 30),
    val quietTo: LocalTime = LocalTime.of(7, 0),
    /** For all alerts of the app together. */
    val maxPerDay: Int = 2,
)

data class AlertContext(
    val now: Instant,
    val zone: ZoneId,
    /** Advice for `gymDay(now, zone)`. */
    val advice: Advice,
    val usual: UsualTime,
    val log: List<SentAlert>,
    /** Days with any finished workout, today included. */
    val workoutDays: Set<LocalDate>,
    val workoutRunning: Boolean = false,
    val settings: AlertSettings = AlertSettings(),
)

data class PlannedAlert(
    /** Send at this time; equal to `now` when it is due. */
    val at: Instant,
    val kind: AlertKind,
    val title: String,
    val text: String,
    val actions: List<AlertAction>,
)

/**
 * Decides the next alert of today, or none. Ask again after anything changes (an alert sent or answered, a workout,
 * a setting) and early each day; it never plans beyond today.
 */
object AlertPlanner {
    const val BEFORE_MINUTES = 45L
    const val LAST_CALL_MINUTES = 60L
    /** A last call that the phone delivers more than this late is dropped (judgement). */
    const val LATE_MINUTES = 60L
    /** A first alert that the phone delivers late still goes out this long after your usual time (judgement). */
    const val FIRST_LATE_MINUTES = 15L
    const val QUIETER_AFTER = 3
    const val STOP_AFTER = 8
    const val TOMORROW_PER_WEEK = 2
    const val MAX_TEXT = 90

    /**
     * Days in a row, up to yesterday, on which you got alerts and did nothing. Days without alerts don't count
     * either way; a tap or a workout ends the run.
     */
    fun ignoredDays(log: List<SentAlert>, workoutDays: Set<LocalDate>, today: LocalDate, zone: ZoneId): Int {
        val byDay = log.filter { it.kind != AlertKind.OTHER }.groupBy { gymDay(it.at, zone) }
        val tapped = log.filter { it.response != AlertResponse.NONE }.map { gymDay(it.at, zone) }
        val reset = (workoutDays + tapped)
            .filter { it <= today }.maxOrNull()
        return byDay.keys.count { it < today && (reset == null || it > reset) }
    }

    fun next(c: AlertContext): PlannedAlert? {
        val s = c.settings
        val today = gymDay(c.now, c.zone)
        val workout = c.advice.workout
        if (!s.enabled || workout == null || c.workoutRunning || today in c.workoutDays) return null

        val sentToday = c.log.filter { gymDay(it.at, c.zone) == today }
        if (sentToday.any { it.response != AlertResponse.NONE && it.response != AlertResponse.TAPPED }) return null
        val ignored = ignoredDays(c.log, c.workoutDays, today, c.zone)
        val cap = if (ignored >= QUIETER_AFTER) minOf(1, s.maxPerDay) else s.maxPerDay
        if (sentToday.size >= cap) return null

        val date = if (c.usual.time.hour < DAY_STARTS_HOUR) today.plusDays(1) else today
        val usual = date.atTime(c.usual.time)
        val now = LocalDateTime.ofInstant(c.now, c.zone)
        fun sentKind(vararg k: AlertKind) = sentToday.any { it.kind in k }

        /** [target] moved to now or out of the quiet hours [s], if that is still before [latest]. */
        fun slot(target: LocalDateTime, latest: LocalDateTime, s: AlertSettings = c.settings): Instant? {
            var t = if (now > target) now else target
            if (isQuiet(t.toLocalTime(), s)) {
                var end = t.toLocalDate().atTime(s.quietTo)
                if (end <= t) end = end.plusDays(1)
                t = end
            }
            if (t > latest || gymDay(t.atZone(c.zone).toInstant(), c.zone) != today) return null
            val at = t.atZone(c.zone).toInstant()
            return if (at < c.now) c.now else at
        }

        val first = !sentKind(AlertKind.GYM_SOON, AlertKind.WELCOME_BACK, AlertKind.ASK_TIME)
        val before = usual.minusMinutes(BEFORE_MINUTES)
        // If you train early, the morning quiet hours end in time for the one alert before it.
        val early = before.toLocalTime().let { it.hour in DAY_STARTS_HOUR..11 && isQuiet(it, s) }
        val firstSlot = if (!first) null else slot(
            before, usual.plusMinutes(FIRST_LATE_MINUTES), if (early) s.copy(quietTo = before.toLocalTime()) else s,
        )
        val call = usual.plusMinutes(LAST_CALL_MINUTES)
        // The last call is never pushed to the next morning.
        fun callSlot(): Instant? = if (isQuiet(call.toLocalTime(), s)) null else slot(call, call.plusMinutes(LATE_MINUTES))

        if (ignored >= STOP_AFTER) {
            val since = lastReset(c, today)
            val asked = c.log.any { it.kind == AlertKind.ASK_TIME && (since == null || gymDay(it.at, c.zone) > since) }
            if (asked) return null
            // If today's first moment has passed, the question takes the place of the last call.
            val at = firstSlot ?: callSlot() ?: return null
            return PlannedAlert(
                at, AlertKind.ASK_TIME, "Is there a better time?",
                "Gym alerts pause now. Pick a time that suits you, and they start again.",
                listOf(AlertAction.PICK_TIME),
            )
        }

        // Your own sport has no 20 minute version.
        val activity = workout.id == Plan.activity.id
        val actions = listOfNotNull(
            AlertAction.START, AlertAction.SHORT.takeUnless { activity },
            AlertAction.TOMORROW.takeIf { tomorrowUsed(c, today) < TOMORROW_PER_WEEK },
        )
        if (firstSlot != null) {
            val missed = c.advice.missed
            val welcome = missed != null && c.log.none { it.kind == AlertKind.WELCOME_BACK && gymDay(it.at, c.zone) > missed }
            val kind = if (welcome) AlertKind.WELCOME_BACK else AlertKind.GYM_SOON
            val name = workout.dayKind.label
            val time = c.usual.time.label()
            val late = LocalDateTime.ofInstant(firstSlot, c.zone) > usual
            val title = if (welcome) pick(today, "Good to see you", "Fresh start today", "Ready when you are")
            // After your time has passed, naming it would be wrong.
            else if (late) pick(today, "$name today", "Still on: $name", "$name is waiting")
            else pick(today, "$name at $time", "$time: $name", "$name today, $time")
            val tail = if (welcome) pick(today, "Pick it up today.", "One workout is enough.", "Start small if you like.")
            else pick(today, "Get your shoes.", "Fill your bottle.", "See you there.")
            return PlannedAlert(firstSlot, kind, title, text(c.advice.reason, tail), actions)
        }

        if (sentKind(AlertKind.LAST_CALL, AlertKind.ASK_TIME)) return null
        val at = callSlot() ?: return null
        val title = if (activity) pick(today, "Still on today?", "Still time today", "Going out today?")
        else pick(today, "20 minutes is enough", "Got 20 minutes?", "A 20-minute version?")
        val tail = if (activity) pick(today, "Enjoy it.", "Have fun.", "Go and play.")
        else if (workout.isStrength) pick(today, "Three moves, then done.", "Short still counts.", "In and out.")
        else pick(today, "A short walk counts.", "Just step outside.", "Easy pace is fine.")
        // The 20 minute button comes first here.
        val short = actions.sortedBy { if (it == AlertAction.SHORT) 0 else 1 }
        return PlannedAlert(at, AlertKind.LAST_CALL, title, text(c.advice.reason, tail), short)
    }

    fun isQuiet(t: LocalTime, s: AlertSettings): Boolean =
        if (s.quietFrom <= s.quietTo) t >= s.quietFrom && t < s.quietTo else t >= s.quietFrom || t < s.quietTo

    /** "Tomorrow" presses in this week, Monday to Sunday. */
    fun tomorrowUsed(c: AlertContext, today: LocalDate): Int {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return c.log.count { it.response == AlertResponse.TOMORROW && gymDay(it.at, c.zone) >= monday }
    }

    /** The last day with a workout or a tap. */
    private fun lastReset(c: AlertContext, today: LocalDate): LocalDate? =
        (c.workoutDays + c.log.filter { it.response != AlertResponse.NONE }.map { gymDay(it.at, c.zone) })
            .filter { it <= today }.maxOrNull()

    /** A different line each week for the same weekday. */
    private fun pick(day: LocalDate, vararg options: String): String {
        val e = day.toEpochDay()
        return options[Math.floorMod(Math.floorDiv(e, 7L) + Math.floorMod(e, 7L), options.size.toLong()).toInt()]
    }

    /** The reason first, then the light line if it fits. */
    private fun text(reason: String, tail: String): String {
        var out = ""
        for (sentence in reason.split(Regex("(?<=\\.) "))) {
            val longer = if (out.isEmpty()) sentence else "$out $sentence"
            if (longer.length > MAX_TEXT) break
            out = longer
        }
        if (out.isEmpty()) out = reason.take(MAX_TEXT - 1).substringBeforeLast(' ') + "."
        return if (out.length + 1 + tail.length <= MAX_TEXT) "$out $tail" else out
    }
}

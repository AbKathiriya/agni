package com.akash.agni.coach

import com.akash.agni.data.Plan
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.Workout
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

val LA: ZoneId = ZoneId.of("America/Los_Angeles")

/** Monday, 4 January 2027. */
val MON: LocalDate = LocalDate.of(2027, 1, 4)

fun at(day: LocalDate, hour: Int, minute: Int = 0) = LocalDateTime.of(day, LocalTime.of(hour, minute)).atZone(LA).toInstant()

fun lb(v: Double) = WeightUnit.LB.toKg(v)

/** A finished session that logged every set of the workout. */
fun done(day: LocalDate, w: Workout, hour: Int = 18, minute: Int = 30): PastSession {
    val start = at(day, hour, minute)
    val sets = w.blocks.filter { it.kind == com.akash.agni.data.Kind.REPS }
        .flatMap { b -> (1..b.sets).map { SetDone(b.exerciseId, it, reps = b.repsMin) } }
    return PastSession(gymDay(start, LA), w.id, SessionKind.of(w.id), start, start.plusSeconds(2400), sets)
}

/** A random few months of training before [today], in no particular order. */
fun randomHistory(r: Random, today: LocalDate, days: Int = 30): List<PastSession> = (0..days).flatMap { back ->
    if (r.nextInt(100) < 55) return@flatMap emptyList<PastSession>()
    val w = Plan.all[r.nextInt(Plan.all.size)]
    listOf(done(today.minusDays(back.toLong()), w, r.nextInt(5, 23), r.nextInt(60)))
}

package com.akash.agni.sync

import org.json.JSONArray
import org.json.JSONObject

/**
 * How the phone and the Galaxy Watch talk over the Wearable Data Layer.
 *
 * - Phone -> watch: one data item at [TODAY] with today's plan, the weight unit and a starting weight
 *   (plus the "last time" hint) for every rep exercise. Data items stay on the watch, so it works offline.
 * - Watch -> phone: one data item per finished workout at [SESSION_PREFIX]<startedAt>. The phone saves it
 *   (sets, heart rate, calories, XP, Health Connect) and then deletes the item.
 * - Watch -> phone: a [REFRESH] message when the watch app opens, so a new day's plan arrives even if the
 *   phone app has not been opened today.
 *
 * Both apps must have the same application id and be signed with the same key, or the Data Layer drops it.
 */
object WearPaths {
    const val TODAY = "/agni/today"
    const val SESSION_PREFIX = "/agni/session/"
    const val REFRESH = "/agni/refresh"
    const val KEY_JSON = "json"
}

/** Starting weight (kg) and the progression hint the phone player would show for an exercise. */
data class ExerciseHint(val weightKg: Double, val hint: String?)

data class WatchPlan(
    /** LocalDate.toEpochDay() of the day this plan is for. */
    val day: Long,
    /** Plan.valueOf(...) of that day's workout: a workout id, "activity:<name>" or "rest". */
    val planValue: String,
    /** WeightUnit name: "KG" or "LB". */
    val unit: String,
    val doneToday: Boolean,
    /** By exercise id, for every rep exercise in the plan (so any workout started on the watch is pre-filled). */
    val hints: Map<String, ExerciseHint>,
    val sentAt: Long,
)

data class WatchSet(val exerciseId: String, val setIndex: Int, val reps: Int, val weightKg: Double, val seconds: Int)

data class WatchSession(
    val planValue: String,
    val startedAt: Long,
    val endedAt: Long,
    val avgHr: Int?,
    val maxHr: Int?,
    /** Total calories (resting + active) measured by the watch; the phone subtracts the resting part. */
    val kcalTotal: Double?,
    val sets: List<WatchSet>,
)

object WearCodec {

    fun encode(p: WatchPlan): String {
        val hints = JSONObject()
        p.hints.forEach { (id, h) ->
            val o = JSONObject().put("kg", h.weightKg)
            if (h.hint != null) o.put("hint", h.hint)
            hints.put(id, o)
        }
        return JSONObject()
            .put("v", 1)
            .put("day", p.day)
            .put("plan", p.planValue)
            .put("unit", p.unit)
            .put("done", p.doneToday)
            .put("sentAt", p.sentAt)
            .put("hints", hints)
            .toString()
    }

    fun decodePlan(json: String): WatchPlan? = runCatching {
        val o = JSONObject(json)
        val h = o.optJSONObject("hints")
        val hints = mutableMapOf<String, ExerciseHint>()
        if (h != null) {
            for (key in h.keys()) {
                val x = h.getJSONObject(key)
                hints[key] = ExerciseHint(x.optDouble("kg", 0.0), if (x.has("hint")) x.getString("hint") else null)
            }
        }
        WatchPlan(
            day = o.getLong("day"),
            planValue = o.getString("plan"),
            unit = o.optString("unit", "KG"),
            doneToday = o.optBoolean("done", false),
            hints = hints,
            sentAt = o.optLong("sentAt", 0L),
        )
    }.getOrNull()

    fun encode(s: WatchSession): String {
        val sets = JSONArray()
        s.sets.forEach {
            sets.put(
                JSONObject()
                    .put("ex", it.exerciseId)
                    .put("i", it.setIndex)
                    .put("reps", it.reps)
                    .put("kg", it.weightKg)
                    .put("sec", it.seconds)
            )
        }
        val o = JSONObject()
            .put("v", 1)
            .put("plan", s.planValue)
            .put("start", s.startedAt)
            .put("end", s.endedAt)
            .put("sets", sets)
        if (s.avgHr != null) o.put("avgHr", s.avgHr)
        if (s.maxHr != null) o.put("maxHr", s.maxHr)
        if (s.kcalTotal != null && !s.kcalTotal.isNaN()) o.put("kcal", s.kcalTotal)
        return o.toString()
    }

    fun decodeSession(json: String): WatchSession? = runCatching {
        val o = JSONObject(json)
        val arr = o.optJSONArray("sets") ?: JSONArray()
        val sets = (0 until arr.length()).map { i ->
            val x = arr.getJSONObject(i)
            WatchSet(x.getString("ex"), x.getInt("i"), x.optInt("reps"), x.optDouble("kg", 0.0), x.optInt("sec"))
        }
        WatchSession(
            planValue = o.getString("plan"),
            startedAt = o.getLong("start"),
            endedAt = o.getLong("end"),
            avgHr = if (o.has("avgHr")) o.getInt("avgHr") else null,
            maxHr = if (o.has("maxHr")) o.getInt("maxHr") else null,
            kcalTotal = if (o.has("kcal")) o.getDouble("kcal") else null,
            sets = sets,
        )
    }.getOrNull()
}

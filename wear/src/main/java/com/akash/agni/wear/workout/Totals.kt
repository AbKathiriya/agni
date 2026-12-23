package com.akash.agni.wear.workout

import com.akash.agni.data.WeightUnit
import com.akash.agni.sync.ExerciseHint
import org.json.JSONObject
import kotlin.math.roundToInt

/** Heart rate and calories of one workout, across restarts and across more than one exercise. */
data class Totals(
    val hrSum: Long = 0,
    val hrCount: Int = 0,
    val hrMax: Int = 0,
    /** Calories of earlier exercises in this workout. */
    val kcalBase: Double = 0.0,
    /** Calories of the running exercise; Health Services counts them from its start. */
    val kcalNow: Double? = null,
) {
    val avgHr: Int? get() = if (hrCount > 0) (hrSum.toDouble() / hrCount).roundToInt() else null
    val maxHr: Int? get() = hrMax.takeIf { it > 0 }
    val kcal: Double? get() = if (kcalNow == null && kcalBase <= 0) null else kcalBase + (kcalNow ?: 0.0)

    fun heartRate(bpm: Int): Totals =
        if (bpm !in 30..230) this else copy(hrSum = hrSum + bpm, hrCount = hrCount + 1, hrMax = maxOf(hrMax, bpm))

    fun calories(total: Double): Totals = if (total.isNaN() || total < 0) this else copy(kcalNow = total)

    /** A new exercise starts from 0 again. */
    fun newExercise(): Totals = copy(kcalBase = kcalBase + (kcalNow ?: 0.0), kcalNow = null)
}

/** What a workout needs besides the session itself, stored next to it. */
data class Meta(
    val startedAt: Long,
    val unit: WeightUnit,
    val hints: Map<String, ExerciseHint>,
    /** False when he chose to go on without heart rate. */
    val measure: Boolean = true,
    val totals: Totals = Totals(),
    /** Heart rate is missing for part of the workout, because of another app or a sensor error. */
    val heartLost: Boolean = false,
    /** He saw the message about it. */
    val told: Boolean = false,
) {
    fun encode(): String {
        val h = JSONObject()
        hints.forEach { (id, x) -> h.put(id, JSONObject().put("kg", x.weightKg).putOpt("hint", x.hint)) }
        return JSONObject()
            .put("start", startedAt).put("unit", unit.name).put("hints", h).put("measure", measure)
            .put("hrSum", totals.hrSum).put("hrCount", totals.hrCount).put("hrMax", totals.hrMax)
            .put("kcalBase", totals.kcalBase).putOpt("kcal", totals.kcalNow)
            .put("lost", heartLost).put("told", told)
            .toString()
    }

    companion object {
        fun decode(json: String): Meta? = runCatching {
            val o = JSONObject(json)
            val h = o.optJSONObject("hints") ?: JSONObject()
            val hints = mutableMapOf<String, ExerciseHint>()
            for (key in h.keys()) {
                val x = h.getJSONObject(key)
                hints[key] = ExerciseHint(x.optDouble("kg", 0.0), if (x.has("hint")) x.getString("hint") else null)
            }
            Meta(
                startedAt = o.getLong("start"),
                unit = runCatching { WeightUnit.valueOf(o.getString("unit")) }.getOrDefault(WeightUnit.KG),
                hints = hints,
                measure = o.optBoolean("measure", true),
                totals = Totals(
                    hrSum = o.optLong("hrSum"), hrCount = o.optInt("hrCount"), hrMax = o.optInt("hrMax"),
                    kcalBase = o.optDouble("kcalBase", 0.0),
                    kcalNow = if (o.has("kcal")) o.getDouble("kcal") else null,
                ),
                heartLost = o.optBoolean("lost"),
                told = o.optBoolean("told"),
            )
        }.getOrNull()
    }
}

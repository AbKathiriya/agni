package com.akash.agni.sync

import com.akash.agni.data.Block
import com.akash.agni.player.BlockJson
import com.akash.agni.player.DoneSet
import org.json.JSONArray
import org.json.JSONObject

/**
 * How the phone and the Galaxy Watch talk over the Wearable Data Layer.
 *
 * - Phone -> watch: one data item at [TODAY] with today's plan, the weight unit and a starting weight
 *   (plus the "last time" hint) for every rep exercise. Data items stay on the watch, so it works offline.
 * - Watch -> phone: one data item per finished workout at [SESSION_PREFIX]<startedAt>. The phone saves it
 *   (sets, heart rate, calories, XP, Health Connect), puts a confirmation at [SAVED_PREFIX]<startedAt> and then
 *   deletes the item. The watch keeps its copy until it sees the confirmation or its item is gone.
 * - Watch -> phone: a [REFRESH] message when the watch app opens, so a new day's plan arrives even if the
 *   phone app has not been opened today.
 *
 * - Both ways, while a workout runs: each device keeps one data item at [LIVE] with the workout as it is there,
 *   and takes over the other's when that is newer (see [LiveSync]). So both show the same exercise and timer.
 * - Watch -> phone, while a workout runs: a [PULSE] message with the heart rate every few seconds. It is only
 *   for the open player, so nothing wakes up for it.
 *
 * The two apps can be different builds for some days. So fields are only ever added, and always optional:
 * an old build ignores them, and a new build copes without them.
 *
 * Both apps must have the same application id and be signed with the same key, or the Data Layer drops it.
 */
object WearPaths {
    const val TODAY = "/agni/today"
    const val SESSION_PREFIX = "/agni/session/"
    const val SAVED_PREFIX = "/agni/saved/"
    const val REFRESH = "/agni/refresh"
    /** Present while the watch records a workout: [KEY_STARTED] and [KEY_PLAN]. */
    const val RUNNING = "/agni/running"
    const val LIVE = "/agni/live"
    const val PULSE = "/agni/pulse"
    /** The phone opens this on the watch, so that a workout started on the phone shows there at once. */
    const val OPEN_WORKOUT = "agni://workout"
    /** What the watch app says it can do (res/values/wear.xml), so that the phone finds it. */
    const val WATCH_APP = "agni_watch"
    const val KEY_STARTED = "startedAt"
    const val KEY_PLAN = "plan"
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
    /** The exact blocks for today when they differ from the plan (the coach changed them); null = use the plan. */
    val blocks: List<Block>? = null,
    val stepGoal: Int? = null,
    val calorieTarget: Int? = null,
)

data class WatchSet(
    val exerciseId: String,
    val setIndex: Int,
    val reps: Int,
    val weightKg: Double,
    val seconds: Int,
    /** Reps left in the tank, 0..4. */
    val rir: Int? = null,
)

fun DoneSet.toWatchSet() = WatchSet(exerciseId, setIndex, reps, weightKg, seconds, rir)

data class WatchSession(
    val planValue: String,
    val startedAt: Long,
    val endedAt: Long,
    val avgHr: Int?,
    val maxHr: Int?,
    /** Total calories (resting + active) measured by the watch; the phone subtracts the resting part. */
    val kcalTotal: Double?,
    val sets: List<WatchSet>,
    val title: String? = null,
    /** The blocks that were done, when the watch knows them. */
    val blocks: List<Block>? = null,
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
            .putOpt("blocks", p.blocks?.let(BlockJson::encode))
            .putOpt("stepGoal", p.stepGoal)
            .putOpt("kcalTarget", p.calorieTarget)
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
            blocks = blocks(o),
            stepGoal = intOrNull(o, "stepGoal"),
            calorieTarget = intOrNull(o, "kcalTarget"),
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
                    .putOpt("rir", it.rir)
            )
        }
        val o = JSONObject()
            .put("v", 1)
            .put("plan", s.planValue)
            .put("start", s.startedAt)
            .put("end", s.endedAt)
            .put("sets", sets)
            .putOpt("title", s.title)
            .putOpt("blocks", s.blocks?.let(BlockJson::encode))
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
            WatchSet(x.getString("ex"), x.getInt("i"), x.optInt("reps"), x.optDouble("kg", 0.0), x.optInt("sec"), intOrNull(x, "rir"))
        }
        WatchSession(
            planValue = o.getString("plan"),
            startedAt = o.getLong("start"),
            endedAt = o.getLong("end"),
            avgHr = if (o.has("avgHr")) o.getInt("avgHr") else null,
            maxHr = if (o.has("maxHr")) o.getInt("maxHr") else null,
            kcalTotal = if (o.has("kcal")) o.getDouble("kcal") else null,
            sets = sets,
            title = if (o.has("title")) o.getString("title") else null,
            blocks = blocks(o),
        )
    }.getOrNull()

    /** Blocks that this build cannot read (a newer exercise) count as absent, so that nothing else is lost. */
    private fun blocks(o: JSONObject): List<Block>? =
        o.optJSONArray("blocks")?.let { runCatching { BlockJson.decode(it) }.getOrNull() }

    private fun intOrNull(o: JSONObject, key: String): Int? = if (o.has(key)) o.optInt(key) else null
}

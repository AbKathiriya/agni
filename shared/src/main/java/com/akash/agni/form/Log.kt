package com.akash.agni.form

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Your answer about one check: the test that decides whether the camera check stays in the app. */
data class CheckRecord(
    val date: String,
    val move: Move,
    /** Reps, or seconds for a hold. */
    val counted: Int,
    val real: Int,
    val faults: List<String>,
    val right: Boolean,
) {
    /** A count within one rep, or a hold within three seconds. */
    val closeEnough: Boolean get() = kotlin.math.abs(counted - real) <= if (move.hold) 3 else 1
    /** The check showed something to fix, and you say that it was not right. */
    val falseAlarm: Boolean get() = faults.isNotEmpty() && !right
}

data class MoveSummary(val move: Move, val sets: Int, val closeEnough: Int, val falseAlarms: Int)

/** The answers, one JSON object per line. A line that cannot be read is skipped, not fatal. */
class CheckLog(private val file: File) {
    fun add(r: CheckRecord) {
        file.parentFile?.mkdirs()
        val o = JSONObject()
            .put("date", r.date).put("move", r.move.id).put("counted", r.counted).put("real", r.real)
            .put("faults", JSONArray(r.faults)).put("right", r.right)
        file.appendText(o.toString() + "\n")
    }

    fun read(): List<CheckRecord> {
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { line ->
            runCatching {
                val o = JSONObject(line)
                val faults = o.getJSONArray("faults")
                CheckRecord(
                    o.getString("date"), Move.of(o.getString("move"))!!, o.getInt("counted"), o.getInt("real"),
                    List(faults.length()) { faults.getString(it) }, o.getBoolean("right"),
                )
            }.getOrNull()
        }
    }

    fun summary(): List<MoveSummary> = read().groupBy { it.move }.map { (move, list) ->
        MoveSummary(move, list.size, list.count { it.closeEnough }, list.count { it.falseAlarm })
    }.sortedBy { it.move }
}

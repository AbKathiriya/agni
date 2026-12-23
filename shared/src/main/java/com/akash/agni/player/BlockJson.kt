package com.akash.agni.player

import com.akash.agni.data.Block
import com.akash.agni.data.Exercises
import com.akash.agni.data.Intervals
import com.akash.agni.data.Kind
import org.json.JSONArray
import org.json.JSONObject

/** Block to JSON and back, for the stored session and the watch sync. */
internal object BlockJson {

    fun encode(blocks: List<Block>): JSONArray {
        val out = JSONArray()
        blocks.forEach { b ->
            val swaps = JSONArray()
            b.swaps.forEach { swaps.put(it) }
            val o = JSONObject()
                .put("ex", b.exerciseId).put("kind", b.kind.name).put("sets", b.sets)
                .put("min", b.repsMin).put("max", b.repsMax).put("sec", b.seconds)
                .put("side", b.perSide).put("rest", b.restSec).put("warm", b.warmupSet)
                .put("swaps", swaps)
            b.intervals?.let { o.put("hard", it.hardSec).put("easy", it.easySec) }
            out.put(o)
        }
        return out
    }

    /** Throws if a block is broken or names an exercise or kind that this build does not have. */
    fun decode(array: JSONArray): List<Block> = (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        val id = o.getString("ex")
        require(id in Exercises.byId) { "unknown exercise $id" }
        val swaps = o.optJSONArray("swaps") ?: JSONArray()
        Block(
            exerciseId = id,
            kind = Kind.valueOf(o.getString("kind")),
            sets = o.getInt("sets"),
            repsMin = o.optInt("min"),
            repsMax = o.optInt("max"),
            seconds = o.optInt("sec"),
            perSide = o.optBoolean("side"),
            restSec = o.optInt("rest"),
            swaps = (0 until swaps.length()).map { swaps.getString(it) }.filter { it in Exercises.byId },
            warmupSet = o.optBoolean("warm"),
            intervals = if (o.has("hard")) Intervals(o.getInt("hard"), o.optInt("easy")) else null,
        )
    }
}

package com.akash.agni.player

import org.json.JSONArray
import org.json.JSONObject

/** What is still readable of a stored session that cannot be resumed. */
data class Header(val planValue: String, val title: String, val startedAt: Long, val endedAt: Long?, val cardioOnly: Boolean)

/** The stored form of a [Session]. It holds the blocks themselves, so a resume survives a changed plan. */
object SessionCodec {
    private const val VERSION = 1

    fun encode(s: Session): String {
        val starts = JSONArray()
        s.starts.forEach { starts.put(JSONObject().put("reps", it.reps).put("kg", it.weightKg).put("warmKg", it.warmupWeightKg)) }
        val sets = JSONArray()
        s.sets.forEach {
            sets.put(
                JSONObject()
                    .put("ex", it.exerciseId).put("i", it.setIndex).put("reps", it.reps).put("kg", it.weightKg)
                    .put("sec", it.seconds).put("at", it.at).put("block", it.blockIndex)
                    .putOpt("rir", it.rir)
            )
        }
        return JSONObject()
            .put("v", VERSION)
            .put("plan", s.planValue).put("title", s.title).put("cardioOnly", s.cardioOnly)
            .put("blocks", BlockJson.encode(s.blocks)).put("starts", starts)
            .put("start", s.startedAt).put("block", s.blockIndex).put("set", s.set).put("phase", s.phase.name)
            .putOpt("endsAt", s.phaseEndsAt).putOpt("leftMs", s.pausedLeftMs).put("total", s.phaseTotalSec)
            .putOpt("pausedAt", s.pausedAt).put("pausedMs", s.pausedTotalMs).putOpt("end", s.endedAt)
            .put("reps", s.reps).put("kg", s.weightKg)
            .put("nextBlock", s.nextBlockIndex).put("nextSet", s.nextSet)
            .put("sets", sets).put("cueMark", s.cueMark)
            .put("rev", s.rev).put("auto", s.auto)
            .toString()
    }

    /** Null if the text is broken, from a newer format, or uses an exercise that this build does not have. */
    fun decode(json: String): Session? = runCatching {
        val o = JSONObject(json)
        require(o.getInt("v") == VERSION)
        val blocks = BlockJson.decode(o.getJSONArray("blocks"))
        val starts = o.getJSONArray("starts").objects().map {
            SetStart(it.optInt("reps"), it.optDouble("kg", 0.0), it.optDouble("warmKg", 0.0))
        }
        val s = Session(
            planValue = o.getString("plan"),
            title = o.optString("title"),
            blocks = blocks,
            cardioOnly = o.optBoolean("cardioOnly"),
            starts = starts,
            startedAt = o.getLong("start"),
            blockIndex = o.getInt("block"),
            set = o.getInt("set"),
            phase = Phase.valueOf(o.getString("phase")),
            phaseEndsAt = o.longOrNull("endsAt"),
            pausedLeftMs = o.longOrNull("leftMs"),
            phaseTotalSec = o.getInt("total"),
            pausedAt = o.longOrNull("pausedAt"),
            pausedTotalMs = o.optLong("pausedMs"),
            endedAt = o.longOrNull("end"),
            reps = o.optInt("reps"),
            weightKg = o.optDouble("kg", 0.0),
            nextBlockIndex = o.optInt("nextBlock"),
            nextSet = o.optInt("nextSet", 1),
            sets = sets(o),
            cueMark = o.optLong("cueMark", -1),
            rev = o.optInt("rev"),
            auto = o.optInt("auto"),
        )
        require(starts.size == blocks.size)
        // A session with no blocks is only valid once it is over.
        if (blocks.isEmpty()) require(s.phase == Phase.DONE)
        else require(s.blockIndex in blocks.indices && s.nextBlockIndex in blocks.indices && s.sets.all { it.blockIndex in blocks.indices })
        s
    }.getOrNull()

    /** The logged sets of a session that [decode] refuses, so that they can still be saved. */
    fun salvageSets(json: String): Pair<Header, List<DoneSet>>? = runCatching {
        val o = JSONObject(json)
        val header = Header(
            planValue = o.getString("plan"),
            title = o.optString("title"),
            startedAt = o.getLong("start"),
            endedAt = o.longOrNull("end"),
            cardioOnly = o.optBoolean("cardioOnly"),
        )
        header to sets(o)
    }.getOrNull()

    /** A broken set is left out; the others are kept. */
    private fun sets(o: JSONObject): List<DoneSet> = o.getJSONArray("sets").let { array ->
        (0 until array.length()).mapNotNull { i ->
            runCatching {
                val x = array.getJSONObject(i)
                DoneSet(
                    exerciseId = x.getString("ex"), setIndex = x.getInt("i"), reps = x.optInt("reps"),
                    weightKg = x.optDouble("kg", 0.0), seconds = x.optInt("sec"),
                    rir = if (x.has("rir")) x.getInt("rir") else null, at = x.optLong("at"),
                    blockIndex = x.optInt("block"),
                )
            }.getOrNull()
        }
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.longOrNull(key: String): Long? = if (has(key)) getLong(key) else null
}

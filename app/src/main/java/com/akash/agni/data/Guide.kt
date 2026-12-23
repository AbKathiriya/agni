package com.akash.agni.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

/** Seconds to lower, hold and lift in one rep. */
data class Tempo(val downSec: Int, val pauseSec: Int, val upSec: Int)

data class Mistake(val see: String, val fix: String)

/** A careful first-day guess in pounds, because the gym's weights are in lb. [each] means per hand. */
data class StartWeight(val minLb: Int, val maxLb: Int, val each: Boolean)

/** How to do one exercise. [easier] and [harder] are an exercise id or a short text. */
data class ExerciseGuide(
    val id: String,
    val why: String,
    val feel: String,
    val notFeel: String,
    val setup: List<String>,
    val steps: List<String>,
    val breathe: String,
    /** Null for holds and cardio, which have no reps. */
    val tempo: Tempo?,
    val mistakes: List<Mistake>,
    val easier: String,
    val harder: String,
    val stop: String,
    val startLb: StartWeight?,
    /** Short lines that are spoken during a set. */
    val voice: List<String>,
    /** An exercise id to learn before this one. */
    val learnFirst: String?,
    /** The page the technique was checked against, or null if it was not checked. */
    val source: String?,
)

/** What to do when a body area hurts. */
data class PainAdvice(
    val area: String,
    val label: String,
    val now: List<String>,
    val avoid: List<String>,
    val instead: List<String>,
    val help: List<String>,
    val source: String,
)

data class Guide(
    val disclaimer: String,
    val emergency: String,
    val emergencySource: String,
    val safety: List<String>,
    val exercises: Map<String, ExerciseGuide>,
    val pain: List<PainAdvice>,
) {
    companion object {
        const val ASSET = "guide.json"

        /** On a device: `Guide.load(context.assets::open)`. */
        fun load(open: (String) -> InputStream): Guide = parse(open(ASSET).bufferedReader().use { it.readText() })

        fun parse(json: String): Guide {
            val root = JSONObject(json)
            val emergency = root.getJSONObject("emergency")
            return Guide(
                disclaimer = root.getString("disclaimer"),
                emergency = emergency.getString("text"),
                emergencySource = emergency.getString("source"),
                safety = root.getJSONArray("safety").strings(),
                exercises = root.getJSONArray("exercises").objects().map(::exercise).associateBy { it.id },
                pain = root.getJSONArray("pain").objects().map(::pain),
            )
        }

        private fun exercise(o: JSONObject) = ExerciseGuide(
            id = o.getString("id"),
            why = o.getString("why"),
            feel = o.getString("feel"),
            notFeel = o.getString("notFeel"),
            setup = o.getJSONArray("setup").strings(),
            steps = o.getJSONArray("steps").strings(),
            breathe = o.getString("breathe"),
            tempo = o.objectOrNull("tempo")?.let { Tempo(it.getInt("downSec"), it.getInt("pauseSec"), it.getInt("upSec")) },
            mistakes = o.getJSONArray("mistakes").objects().map { Mistake(it.getString("see"), it.getString("fix")) },
            easier = o.getString("easier"),
            harder = o.getString("harder"),
            stop = o.getString("stop"),
            startLb = o.objectOrNull("startLb")?.let { StartWeight(it.getInt("min"), it.getInt("max"), it.getBoolean("each")) },
            voice = o.getJSONArray("voice").strings(),
            learnFirst = o.stringOrNull("learnFirst"),
            source = o.stringOrNull("source"),
        )

        private fun pain(o: JSONObject) = PainAdvice(
            area = o.getString("area"),
            label = o.getString("label"),
            now = o.getJSONArray("now").strings(),
            avoid = o.getJSONArray("avoid").strings(),
            instead = o.getJSONArray("instead").strings(),
            help = o.getJSONArray("help").strings(),
            source = o.getString("source"),
        )

        private fun JSONArray.strings() = List(length()) { getString(it) }
        private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
        private fun JSONObject.objectOrNull(key: String) = if (isNull(key)) null else getJSONObject(key)
        // optString would turn a JSON null into the text "null".
        private fun JSONObject.stringOrNull(key: String) = if (isNull(key)) null else getString(key)
    }
}

package com.akash.agni.data

/** A muscle that the body picture can show (see figure/BodyMap). */
enum class BodyPart(val label: String) {
    CHEST("chest"), SHOULDERS("shoulders"), BICEPS("front of the arms"), TRICEPS("back of the arms"),
    ABS("stomach"), OBLIQUES("sides of the stomach"), QUADS("front of the thighs"),
    UPPER_BACK("middle of the back"), LATS("sides of the back"), LOWER_BACK("lower back"),
    GLUTES("buttocks"), HAMSTRINGS("back of the thighs"), CALVES("calves"),
}

/** A place that the exercise must not hurt. */
enum class PainSpot { NECK, SHOULDER, WRIST, LOWER_BACK, KNEE, BEHIND_KNEE, CHEST }

/**
 * Where you feel an exercise when you do it right, and where it must not hurt. Each is one short line that you
 * can read between two reps. [main] are the target muscles, [helpers] the ones that work along.
 */
data class Feel(
    val feel: String,
    val noPain: String,
    val main: Set<BodyPart>,
    val helpers: Set<BodyPart>,
    val spots: Set<PainSpot>,
)

/** One entry per exercise of [Exercises]. Both apps show these, so the watch has them without the phone. */
object Feels {
    private val chest = BodyPart.CHEST; private val delts = BodyPart.SHOULDERS
    private val biceps = BodyPart.BICEPS; private val triceps = BodyPart.TRICEPS
    private val abs = BodyPart.ABS; private val sides = BodyPart.OBLIQUES
    private val quads = BodyPart.QUADS; private val glutes = BodyPart.GLUTES
    private val hams = BodyPart.HAMSTRINGS; private val calves = BodyPart.CALVES
    private val midBack = BodyPart.UPPER_BACK; private val lats = BodyPart.LATS

    private fun f(
        feel: String, noPain: String, main: Set<BodyPart>, spots: Set<PainSpot>, helpers: Set<BodyPart> = emptySet(),
    ) = Feel(feel, noPain, main, helpers, spots)

    private val back = setOf(PainSpot.LOWER_BACK)
    private val kneeBack = setOf(PainSpot.KNEE, PainSpot.LOWER_BACK)
    private val neckBack = setOf(PainSpot.NECK, PainSpot.LOWER_BACK)
    private val shoulderBack = setOf(PainSpot.SHOULDER, PainSpot.LOWER_BACK)
    private val wristBack = setOf(PainSpot.WRIST, PainSpot.SHOULDER, PainSpot.LOWER_BACK)

    /** Cardio: chest pain is the one that matters most. */
    private fun cardio(feel: String, main: Set<BodyPart>, helpers: Set<BodyPart> = emptySet()) =
        f(feel, "Chest or any joint", main, setOf(PainSpot.CHEST, PainSpot.KNEE), helpers)

    val byId: Map<String, Feel> = mapOf(
        // ---------- Legs ----------
        "goblet_squat" to f("Thighs and buttocks", "Knees or lower back", setOf(quads, glutes), kneeBack, setOf(abs)),
        "db_rdl" to f("Back of thighs, buttocks", "Lower back", setOf(hams, glutes), back),
        "split_squat" to f("Front thigh and buttock", "Front knee or lower back", setOf(quads, glutes), kneeBack),
        "trx_split_squat" to f("Front thigh and buttock", "Front knee or shoulders", setOf(quads, glutes), setOf(PainSpot.KNEE, PainSpot.SHOULDER)),
        "cable_pull_through" to f("Buttocks, back of thighs", "Lower back", setOf(glutes, hams), back),
        "leg_curl" to f("Back of thighs", "Behind knees or lower back", setOf(hams), setOf(PainSpot.BEHIND_KNEE, PainSpot.LOWER_BACK)),
        "leg_press" to f("Thighs and buttocks", "Knees or lower back", setOf(quads, glutes), kneeBack),
        "glute_bridge" to f("Buttocks, back of thighs", "Lower back", setOf(glutes, hams), back),
        "walking_lunge" to f("Thighs and buttocks", "Knees or lower back", setOf(quads, glutes), kneeBack),
        "step_up" to f("Front thigh and buttock", "Knees or lower back", setOf(quads, glutes), kneeBack),

        // ---------- Back ----------
        "lat_pulldown" to f("Sides of your back", "Neck or shoulder joints", setOf(lats), setOf(PainSpot.NECK, PainSpot.SHOULDER), setOf(biceps, midBack)),
        "band_pulldown" to f("Sides of your back", "Neck or shoulder joints", setOf(lats), setOf(PainSpot.NECK, PainSpot.SHOULDER), setOf(biceps, midBack)),
        "chest_supported_row" to f("Middle and sides of back", "Neck or lower back", setOf(midBack, lats), neckBack, setOf(biceps)),
        "db_row" to f("Side of your back", "Neck or lower back", setOf(lats), neckBack, setOf(midBack, biceps)),
        "trx_row" to f("Middle of your back", "Neck or lower back", setOf(midBack), neckBack, setOf(lats, biceps)),
        "cable_row" to f("Middle of your back", "Lower back", setOf(midBack), back, setOf(lats, biceps)),

        // ---------- Chest and shoulders ----------
        "db_bench" to f("Chest, back of upper arms", "Shoulder joints, lower back", setOf(chest, triceps), shoulderBack, setOf(delts)),
        "machine_chest_press" to f("Chest, back of upper arms", "Shoulder joints, lower back", setOf(chest, triceps), shoulderBack, setOf(delts)),
        "incline_pushup" to f("Chest, back of upper arms", "Wrists, shoulders, low back", setOf(chest, triceps), wristBack, setOf(abs, delts)),
        "knee_pushup" to f("Chest, back of upper arms", "Wrists, shoulders, low back", setOf(chest, triceps), wristBack, setOf(abs, delts)),
        "pushup" to f("Chest, back of upper arms", "Wrists, shoulders, low back", setOf(chest, triceps), wristBack, setOf(abs, delts)),
        "db_shoulder_press" to f("Shoulders, back of arms", "Neck, shoulder, low back", setOf(delts, triceps), neckBack + PainSpot.SHOULDER),
        "machine_shoulder_press" to f("Shoulders, back of arms", "Neck, shoulder, low back", setOf(delts, triceps), neckBack + PainSpot.SHOULDER),

        // ---------- Core ----------
        "dead_bug" to f("Deep in your stomach", "Neck or lower back", setOf(abs), neckBack, setOf(sides)),
        "plank" to f("Stomach and buttocks", "Lower back or shoulders", setOf(abs, glutes), shoulderBack, setOf(sides)),
        "side_plank" to f("Side of your stomach, hip", "Shoulder or lower back", setOf(sides, glutes), shoulderBack, setOf(abs)),
        "pallof_press" to f("Stomach and your sides", "Lower back or shoulders", setOf(abs, sides), shoulderBack),
        "bird_dog" to f("Buttocks and stomach", "Neck or lower back", setOf(glutes, abs), neckBack),

        // ---------- Cardio ----------
        "bike_warmup" to cardio("Legs get warm", setOf(quads), setOf(glutes, calves)),
        "treadmill_warmup" to cardio("Legs get warm", setOf(calves, glutes), setOf(quads, hams)),
        "bike_intervals" to cardio("Thighs, heart and lungs", setOf(quads), setOf(glutes, calves)),
        "elliptical_intervals" to cardio("Legs, heart and lungs", setOf(quads, glutes), setOf(hams, calves)),
        "stair_climber" to cardio("Buttocks, thighs, calves", setOf(glutes, quads, calves)),
        "incline_walk" to cardio("Calves and buttocks", setOf(calves, glutes), setOf(hams, quads)),
        "free_activity" to cardio("Heart and lungs", emptySet(), setOf(quads, calves)),
        "long_walk" to cardio("Legs, light", setOf(calves, quads), setOf(glutes, hams)),
    )
}

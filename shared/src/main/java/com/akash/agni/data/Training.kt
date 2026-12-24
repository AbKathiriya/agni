package com.akash.agni.data

import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate

enum class Kind { REPS, TIMED, CARDIO }

/** What you add weight with. Dumbbells go up in big steps, so they need more reps before a step (see RepRule). */
enum class Load { BODY, DUMBBELL, MACHINE, CABLE, BAND, CARDIO }

/** Large muscle groups, used to see what is rested and to count weekly sets. */
enum class Muscle(val label: String) {
    QUADS("Thighs"), HAMSTRINGS("Hamstrings"), GLUTES("Glutes"),
    BACK("Back"), CHEST("Chest"), SHOULDERS("Shoulders"), CORE("Core"),
}

/** What a day is about. Every screen, widget and the watch take their color and figure from this. */
enum class DayKind(val label: String) { LEGS("Legs"), UPPER("Upper body"), FULL("Whole body"), WALK("Walk"), REST("Rest") }

data class Exercise(
    val id: String,
    val name: String,
    val muscles: String,
    val equipment: String,
    val cues: List<String>,
    /** Folder in assets/exercises (start and end photos, from the public-domain free-exercise-db). */
    val imageId: String?,
    val load: Load = Load.BODY,
    val works: Set<Muscle> = emptySet(),
) {
    /** Two frames (start, end position) that the player alternates to show the movement. */
    val frames: List<String>
        get() = imageId?.let { listOf("file:///android_asset/exercises/$it/0.jpg", "file:///android_asset/exercises/$it/1.jpg") }.orEmpty()

    val youtubeUrl: String
        get() = "https://m.youtube.com/results?search_query=" +
            URLEncoder.encode("$name proper form tutorial", "UTF-8")
}

/** Hard and easy parts that repeat inside a cardio block. What is left at the end is an easy finish. */
data class Intervals(val hardSec: Int, val easySec: Int) {
    val roundSec get() = hardSec + easySec
    /** Full rounds that fit in [totalSec]. */
    fun rounds(totalSec: Int) = totalSec / roundSec
    fun isHard(elapsedSec: Int, totalSec: Int) =
        elapsedSec < rounds(totalSec) * roundSec && elapsedSec % roundSec < hardSec
}

/** One exercise inside a workout. Reps for REPS, seconds per set for TIMED, total seconds for CARDIO. */
data class Block(
    val exerciseId: String,
    val kind: Kind = Kind.REPS,
    val sets: Int = 3,
    val repsMin: Int = 0,
    val repsMax: Int = 0,
    val seconds: Int = 0,
    val perSide: Boolean = false,
    val restSec: Int = 60,
    /** Other exercises for the same muscles, best first: for a busy machine, or a harder or easier version. */
    val swaps: List<String> = emptyList(),
    /** One light set before the first real set. It is logged as set 0 and never counts for progress. */
    val warmupSet: Boolean = false,
    val intervals: Intervals? = null,
) {
    val exercise get() = Exercises.byId.getValue(exerciseId)
    val prescription: String
        get() = when (kind) {
            Kind.REPS -> "$sets × " + (if (repsMax > repsMin) "$repsMin–$repsMax" else "$repsMin") + if (perSide) " / side" else ""
            Kind.TIMED -> "$sets × ${seconds}s" + if (perSide) " / side" else ""
            Kind.CARDIO -> "${seconds / 60} min"
        }
}

data class Workout(
    val id: String,
    val title: String,
    val minutes: Int,
    val xp: Int,
    val blocks: List<Block>,
    val cardioOnly: Boolean = false,
    val dayKind: DayKind = DayKind.WALK,
) {
    /** Muscles that get at least one real set. */
    val works: Set<Muscle> get() = blocks.flatMap { it.exercise.works }.toSet()
    val summary get() = "$minutes min · ${blocks.size} " + (if (blocks.size == 1) "block" else "exercises") + " · +$xp XP"
}

/**
 * Every exercise the app knows. Never remove or rename an id: your history points at them.
 * The list fits the gym in Akash's photos: dumbbells 5-50 lb, adjustable benches, Hoist leg press, leg curl, lat pulldown
 * and chest/shoulder press, a cable machine, TRX straps, bands, treadmills, ellipticals, a stair climber and a bike.
 */
object Exercises {
    private val Q = Muscle.QUADS; private val H = Muscle.HAMSTRINGS; private val G = Muscle.GLUTES
    private val B = Muscle.BACK; private val C = Muscle.CHEST; private val S = Muscle.SHOULDERS; private val K = Muscle.CORE

    val all = listOf(
        // ---------- Legs ----------
        Exercise("goblet_squat", "Goblet squat", "Thighs, glutes, core", "Dumbbell",
            listOf("Hold the dumbbell at your chest, elbows down", "Sit down between your heels, chest up", "Knees go the same way as your toes"),
            "Goblet_Squat", Load.DUMBBELL, setOf(Q, G)),
        Exercise("db_rdl", "Romanian deadlift", "Hamstrings, glutes", "Dumbbells",
            listOf("Soft knees, push your hips back", "Dumbbells slide close to your legs", "Stop at a hamstring stretch with a flat back"),
            "Romanian_Deadlift", Load.DUMBBELL, setOf(H, G)),
        Exercise("split_squat", "Split squat", "Thighs, glutes", "Dumbbells, or none",
            listOf("One long step, then your feet stay in place", "Drop the back knee straight down", "Push through the front heel to stand"),
            "Dumbbell_Lunges", Load.DUMBBELL, setOf(Q, G)),
        Exercise("trx_split_squat", "Split squat with a strap", "Thighs, glutes", "TRX strap",
            listOf("Hold a strap with one hand for balance", "Drop the back knee straight down", "Push through the front heel to stand"),
            "Split_Squats", Load.BODY, setOf(Q, G)),
        Exercise("cable_pull_through", "Cable pull-through", "Glutes, hamstrings", "Cable machine + rope",
            listOf("Rope on the low pulley, face away and hold it between your legs", "Push your hips back with soft knees, back flat", "Drive your hips forward and squeeze your glutes; arms just hang"),
            "Pull_Through", Load.CABLE, setOf(G, H)),
        Exercise("leg_curl", "Seated leg curl", "Hamstrings", "Machine",
            listOf("Pad just above your heels", "Curl fully, control the way back"), "Seated_Leg_Curl", Load.MACHINE, setOf(H)),
        Exercise("leg_press", "Leg press", "Thighs, glutes", "Machine",
            listOf("Feet shoulder width, middle of the platform", "Lower until your knees are near 90°, back stays on the pad", "Don't lock your knees at the top"),
            "Leg_Press", Load.MACHINE, setOf(Q, G)),
        Exercise("glute_bridge", "Glute bridge", "Glutes, hamstrings", "Mat, or a dumbbell on your hips",
            listOf("Feet close to your hips; farther away works the hamstrings more", "Squeeze your glutes and hold 1 second at the top"),
            "Butt_Lift_Bridge", Load.DUMBBELL, setOf(G, H)),
        Exercise("walking_lunge", "Walking lunge", "Thighs, glutes", "Dumbbells",
            listOf("Long step, back knee drops toward the floor", "Front knee stays over mid-foot", "Push through the front heel"),
            "Dumbbell_Lunges", Load.DUMBBELL, setOf(Q, G)),
        Exercise("step_up", "Dumbbell step-up", "Glutes, thighs", "Dumbbells + a step box",
            listOf("Whole foot on the box", "Drive up with the front leg, don't push off the back one"), "Dumbbell_Step_Ups", Load.DUMBBELL, setOf(Q, G)),

        // ---------- Back ----------
        Exercise("lat_pulldown", "Lat pulldown", "Back, biceps", "Machine",
            listOf("Pull the bar to your upper chest", "Drive elbows down and back", "Don't lean back much"), "Wide-Grip_Lat_Pulldown", Load.MACHINE, setOf(B)),
        Exercise("band_pulldown", "Band pulldown", "Back, biceps", "Resistance band",
            listOf("Fix the band high, kneel below it", "Pull your elbows down to your ribs", "Go back up slowly"), null, Load.BAND, setOf(B)),
        Exercise("chest_supported_row", "Chest-supported row", "Back", "Dumbbells + inclined bench",
            listOf("Bench at about 30 to 45°, lie face down with your chest on it", "Pull your elbows back toward your hips", "Squeeze your shoulder blades, then lower slowly"),
            "Dumbbell_Incline_Row", Load.DUMBBELL, setOf(B)),
        Exercise("db_row", "One-arm dumbbell row", "Back", "Dumbbell + bench",
            listOf("Flat back, hand and knee on the bench", "Pull your elbow toward your hip"), "One-Arm_Dumbbell_Row", Load.DUMBBELL, setOf(B)),
        Exercise("trx_row", "TRX row", "Back, biceps", "TRX straps",
            listOf("Lean back with straight arms, body in one line", "Pull your chest to the handles", "Stand more upright to make it easier"), "Suspended_Row", Load.BODY, setOf(B)),
        Exercise("cable_row", "Seated cable row", "Back", "Cable",
            listOf("Sit tall, pull to your lower ribs", "Squeeze shoulder blades, slow return"), "Seated_Cable_Rows", Load.CABLE, setOf(B)),

        // ---------- Chest and shoulders ----------
        Exercise("db_bench", "Dumbbell bench press", "Chest, shoulders, triceps", "Dumbbells + bench",
            listOf("Shoulder blades pinched together", "Lower to chest level, elbows about 45°"), "Dumbbell_Bench_Press", Load.DUMBBELL, setOf(C, S)),
        Exercise("machine_chest_press", "Machine chest press", "Chest, shoulders, triceps", "Hoist machine",
            listOf("Handles at the middle of your chest", "Shoulder blades back on the pad", "Press out, then come back slowly"), "Leverage_Chest_Press", Load.MACHINE, setOf(C, S)),
        Exercise("incline_pushup", "Push-up on a bench", "Chest, triceps, core", "Bench against a wall",
            listOf("Push the bench against the wall so that it can't slide", "Body in one straight line", "Lower your chest to the edge, push away"),
            "Incline_Push-Up", Load.BODY, setOf(C, S)),
        Exercise("knee_pushup", "Push-up on your knees", "Chest, triceps, core", "Mat",
            listOf("Straight line from your knees to your head", "Hands just wider than your shoulders", "Chest close to the floor"), null, Load.BODY, setOf(C, S)),
        Exercise("pushup", "Push-up", "Chest, triceps, core", "Floor",
            listOf("Straight line from your heels to your head", "Elbows back at about 45°", "If your hips sag, finish the set on your knees"), "Pushups", Load.BODY, setOf(C, S)),
        Exercise("db_shoulder_press", "Seated shoulder press", "Shoulders", "Dumbbells",
            listOf("Brace your core, don't arch", "Press up and slightly in"), "Dumbbell_Shoulder_Press", Load.DUMBBELL, setOf(S)),
        Exercise("machine_shoulder_press", "Machine shoulder press", "Shoulders", "Hoist machine",
            listOf("Seat so that the handles start at your ears", "Back stays on the pad", "Press up, then come back slowly"), "Machine_Shoulder_Military_Press", Load.MACHINE, setOf(S)),

        // ---------- Core ----------
        Exercise("dead_bug", "Dead bug", "Core", "Mat",
            listOf("Lower back pressed into the floor", "Extend opposite arm and leg slowly", "Exhale as you extend"), "Dead_Bug", Load.BODY, setOf(K)),
        Exercise("plank", "Plank", "Core", "Mat",
            listOf("Elbows under shoulders", "Squeeze glutes, ribs down", "Keep breathing"), "Plank", Load.BODY, setOf(K)),
        Exercise("side_plank", "Side plank", "Core", "Mat",
            listOf("Hips high, body in a straight line", "Stack or stagger your feet"), "Side_Bridge", Load.BODY, setOf(K)),
        Exercise("pallof_press", "Pallof press", "Core", "Cable or band",
            listOf("Stand side-on to the cable", "Press straight out and resist the twist", "Hold 2 seconds"), "Pallof_Press", Load.CABLE, setOf(K)),
        Exercise("bird_dog", "Bird dog", "Core, glutes", "Mat",
            listOf("Reach long, don't rotate your hips", "Pause at full extension"), null, Load.BODY, setOf(K)),

        // ---------- Cardio ----------
        Exercise("bike_warmup", "Easy bike warm-up", "Warm-up", "Stationary bike",
            listOf("Easy pace: you can talk in full sentences", "Pedal a little faster each minute"), "Bicycling_Stationary", Load.CARDIO),
        Exercise("treadmill_warmup", "Easy treadmill warm-up", "Warm-up", "Treadmill",
            listOf("Easy pace: you can talk in full sentences", "Walk a little faster each minute"), "Walking_Treadmill", Load.CARDIO),
        Exercise("bike_intervals", "Bike intervals", "Heart and lungs", "Stationary bike",
            listOf("30 seconds hard, 60 seconds easy", "Hard means that you can't talk"), "Bicycling_Stationary", Load.CARDIO),
        Exercise("elliptical_intervals", "Elliptical intervals", "Heart and lungs", "Elliptical",
            listOf("30 seconds hard, 60 seconds easy", "Push with your legs, not your arms"), "Elliptical_Trainer", Load.CARDIO),
        Exercise("stair_climber", "Stair climber", "Heart, glutes, legs", "Stair climber",
            listOf("Steady pace you can hold for 8 minutes", "Stand upright, hands light on the rails, no leaning", "Push through the whole foot to work the glutes"),
            "Stairmaster", Load.CARDIO),
        Exercise("incline_walk", "Incline treadmill walk", "Easy cardio", "Treadmill",
            listOf("Start at 3 to 5% incline, 2.8 to 3.1 mph (4.5 to 5 km/h)", "Don't hold the rails", "You can talk, but not sing. Heart rate below about 140"),
            "Walking_Treadmill", Load.CARDIO),
        Exercise("free_activity", "Your activity", "Heart and lungs, fun", "Whatever you're playing",
            listOf("Badminton, cricket, swimming, a hike: anything that keeps you moving for 30+ minutes counts",
                "Start a workout on your watch so the calories and heart rate come into Agni",
                "No watch? Log it from the Week tab afterwards"), null, Load.CARDIO),
        Exercise("long_walk", "Brisk outdoor walk", "Easy cardio", "None",
            listOf("Brisk pace, swing your arms", "Good one to do with family"), "Trail_Running_Walking", Load.CARDIO),
    )
    val byId = all.associateBy { it.id }
}

object Plan {
    private val warmup = Block("bike_warmup", Kind.CARDIO, sets = 1, seconds = 300, restSec = 0, swaps = listOf("treadmill_warmup"))
    private val hardEasy = Intervals(hardSec = 30, easySec = 60)

    val lowerCore = Workout(
        "lower_core", "Legs + core", 40, 60, listOf(
            warmup,
            Block("goblet_squat", repsMin = 10, repsMax = 15, restSec = 75, warmupSet = true, swaps = listOf("leg_press")),
            Block("db_rdl", repsMin = 10, repsMax = 15, restSec = 75, swaps = listOf("cable_pull_through")),
            Block("split_squat", repsMin = 8, repsMax = 10, perSide = true, restSec = 75, swaps = listOf("trx_split_squat")),
            Block("leg_curl", sets = 2, repsMin = 12, repsMax = 15, restSec = 60, swaps = listOf("glute_bridge")),
            Block("dead_bug", sets = 2, repsMin = 8, perSide = true, restSec = 45),
            Block("plank", Kind.TIMED, sets = 3, seconds = 30, restSec = 45),
        ), dayKind = DayKind.LEGS,
    )

    val upperConditioning = Workout(
        "upper_cond", "Upper body + intervals", 45, 60, listOf(
            warmup,
            Block("lat_pulldown", repsMin = 10, repsMax = 15, restSec = 75, warmupSet = true, swaps = listOf("band_pulldown")),
            Block("db_bench", repsMin = 10, repsMax = 15, restSec = 75, swaps = listOf("machine_chest_press")),
            Block("chest_supported_row", repsMin = 10, repsMax = 15, restSec = 75, swaps = listOf("trx_row")),
            Block("db_shoulder_press", sets = 2, repsMin = 10, repsMax = 20, restSec = 75, swaps = listOf("machine_shoulder_press")),
            Block("pallof_press", sets = 2, repsMin = 10, perSide = true, restSec = 45),
            Block("bike_intervals", Kind.CARDIO, sets = 1, seconds = 600, restSec = 0, swaps = listOf("elliptical_intervals"), intervals = hardEasy),
        ), dayKind = DayKind.UPPER,
    )

    val fullBody = Workout(
        "full_body", "Whole body", 45, 60, listOf(
            warmup,
            Block("leg_press", repsMin = 12, repsMax = 15, restSec = 75, warmupSet = true, swaps = listOf("goblet_squat")),
            Block("cable_pull_through", repsMin = 12, repsMax = 15, restSec = 75, swaps = listOf("glute_bridge")),
            Block("db_row", repsMin = 10, repsMax = 15, perSide = true, restSec = 60, swaps = listOf("trx_row")),
            Block("incline_pushup", repsMin = 6, repsMax = 12, restSec = 60, swaps = listOf("knee_pushup", "pushup", "machine_chest_press")),
            Block("side_plank", Kind.TIMED, sets = 2, seconds = 25, perSide = true, restSec = 45),
            Block("stair_climber", Kind.CARDIO, sets = 1, seconds = 480, restSec = 0, swaps = listOf("incline_walk")),
        ), dayKind = DayKind.FULL,
    )

    val inclineWalk = Workout(
        "incline_walk", "Incline walk", 30, 30,
        listOf(Block("incline_walk", Kind.CARDIO, sets = 1, seconds = 1800, restSec = 0)), cardioOnly = true
    )

    val longWalk = Workout(
        "long_walk", "Long walk", 45, 30,
        listOf(Block("long_walk", Kind.CARDIO, sets = 1, seconds = 2700, restSec = 0)), cardioOnly = true
    )

    /** A day you replaced with your own sport or activity. The title is set per day (e.g. "Badminton"). */
    val activity = Workout(
        "activity", "Your activity", 45, 30,
        listOf(Block("free_activity", Kind.CARDIO, sets = 1, seconds = 2700, restSec = 0)), cardioOnly = true
    )

    val all = listOf(lowerCore, upperConditioning, fullBody, inclineWalk, longWalk, activity)
    val byId = all.associateBy { it.id }

    /** What a day in the schedule can be: a plan workout id, "activity:<name>", or "rest". */
    fun valueOf(w: Workout?): String = when {
        w == null -> REST
        w.id == activity.id -> "activity:" + w.title
        else -> w.id
    }

    fun fromValue(value: String): Workout? = when {
        value == REST -> null
        value.startsWith("activity:") -> activity.copy(title = value.removePrefix("activity:").ifBlank { "Your activity" })
        else -> byId[value]
    }

    /** The plan for a specific date, after any changes you made (swaps, activities, rest). */
    fun forDate(date: LocalDate, overrides: Map<Long, String>): Workout? {
        val v = overrides[date.toEpochDay()] ?: return forDay(date.dayOfWeek)
        val known = v == REST || v.startsWith("activity:") || byId.containsKey(v)
        return if (known) fromValue(v) else forDay(date.dayOfWeek)
    }

    const val REST = "rest"

    /** null = rest day. */
    fun forDay(day: DayOfWeek): Workout? = when (day) {
        DayOfWeek.MONDAY -> lowerCore
        DayOfWeek.TUESDAY -> inclineWalk
        DayOfWeek.WEDNESDAY -> upperConditioning
        DayOfWeek.THURSDAY -> inclineWalk
        DayOfWeek.FRIDAY -> fullBody
        DayOfWeek.SATURDAY -> longWalk
        DayOfWeek.SUNDAY -> null
    }
}

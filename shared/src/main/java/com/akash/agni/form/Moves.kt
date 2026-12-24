package com.akash.agni.form

/**
 * One thing the check looks at. [fixTitle] and [cue] are shown when it fails in half of the reps, [goodTitle]
 * and [goodDetail] when it passes. A cue is the guide's own "fix" text where one fits.
 */
enum class Check(
    val title: String,
    val goodTitle: String,
    val goodDetail: String,
    val fixTitle: String,
    val cue: String,
) {
    SQUAT_DEPTH("Depth", "Good depth.", "Your thighs came near level.", "Go lower.", "Sit down between your heels, as low as your heels stay flat."),
    SQUAT_CHEST("Chest", "Chest up.", "Your chest stayed up.", "Lift your chest.", "Keep the dumbbell close and your elbows down."),
    SQUAT_HEELS("Heels", "Heels down.", "Your heels stayed on the floor.", "Heels down.", "Do not go as low. Move your feet a little wider."),
    RDL_KNEES("Knees", "Good hinge.", "Your knees stayed almost still.", "Hips back.", "Keep your knees still. Send your hips back."),
    SPLIT_DEPTH("Depth", "Good depth.", "Your back knee came down well.", "Go lower.", "Drop the back knee straight down."),
    SPLIT_CHEST("Chest", "Standing tall.", "Your chest stayed up.", "Stay tall.", "Use less weight and look ahead."),
    PUSH_DEPTH("Depth", "Good depth.", "Your chest came low.", "Go lower.", "Lower your chest toward the floor."),
    PUSH_SAG("Hips", "Straight body.", "Your hips stayed in line.", "Lift your hips.", "Finish the set on your knees."),
    PUSH_PIKE("Hips", "Straight body.", "Your hips stayed in line.", "Lower your hips.", "Make one straight line from your head to your heels."),
    PRESS_HEIGHT("Height", "Full press.", "Your hands went well above your head.", "Press higher.", "Press up until your arms are almost straight."),
    PRESS_BACK("Back", "Steady back.", "You did not lean back.", "Ribs down.", "Pull your ribs down or use less weight."),
    PLANK_SAG("Hips", "Straight line.", "Your hips stayed in line.", "Lift your hips.", "Squeeze your buttocks, or go on your knees."),
    PLANK_PIKE("Hips", "Straight line.", "Your hips stayed in line.", "Lower your hips.", "Lower them in line with your shoulders."),
}

/** The six moves that the camera check knows. */
enum class Move(
    val id: String,
    val label: String,
    val checks: List<Check>,
    /** Points of the near side that must be in the picture. */
    internal val needs: List<Int>,
    /** A hold is timed instead of counted. */
    val hold: Boolean = false,
    /** The body is level, so the phone must lie sideways. */
    val level: Boolean = false,
) {
    GOBLET_SQUAT("goblet_squat", "Goblet squat", listOf(Check.SQUAT_DEPTH, Check.SQUAT_CHEST, Check.SQUAT_HEELS), LEGS),
    RDL("db_rdl", "Romanian deadlift", listOf(Check.RDL_KNEES), LEGS),
    SPLIT_SQUAT("split_squat", "Split squat", listOf(Check.SPLIT_DEPTH, Check.SPLIT_CHEST), LEGS),
    PLANK("plank", "Plank", listOf(Check.PLANK_SAG, Check.PLANK_PIKE), LEGS + Joints.ELBOW, hold = true, level = true),
    PUSH_UP("pushup", "Push-up", listOf(Check.PUSH_DEPTH, Check.PUSH_SAG, Check.PUSH_PIKE), LEGS + ARMS, level = true),
    SHOULDER_PRESS("db_shoulder_press", "Shoulder press", listOf(Check.PRESS_HEIGHT, Check.PRESS_BACK), listOf(Joints.SHOULDER, Joints.HIP) + ARMS);

    companion object {
        fun of(exerciseId: String): Move? = entries.firstOrNull { it.id == exerciseId }
    }
}

private val LEGS = listOf(Joints.SHOULDER, Joints.HIP, Joints.KNEE, Joints.ANKLE)
private val ARMS = listOf(Joints.ELBOW, Joints.WRIST)

/** What the result screen always says: two things that no side view can show. */
const val CAMERA_LIMITS = "The camera cannot see if your lower back is round, or if something hurts. You decide that."

package com.akash.agni.figure

/**
 * How each exercise moves. He copies these without a trainer, so every position shows good form: knees
 * over toes and heels down, a neutral spine and neck, and bones that keep their length through the move.
 */
object ExercisePoses {
    private val cache = HashMap<String, Motion?>()

    /** The motion of [exerciseId], or null when there is none. Equipment is built once and kept. */
    @Synchronized
    fun motion(exerciseId: String): Motion? = cache.getOrPut(exerciseId) { build(exerciseId) }

    private fun build(id: String): Motion? =
        LegPoses.motion(id) ?: FloorPoses.motion(id) ?: CardioPoses.motion(id) ?: PosesUpper.motion(id)

    /** Every id that has a motion here; [PosesUpper] has the upper body ones. */
    val ids: List<String> = listOf(
        "goblet_squat", "db_rdl", "split_squat", "trx_split_squat", "cable_pull_through", "leg_curl", "leg_press",
        "walking_lunge", "step_up", "glute_bridge", "dead_bug", "plank", "side_plank", "bird_dog",
        "bike_warmup", "bike_intervals", "treadmill_warmup", "incline_walk", "stair_climber",
        "elliptical_intervals", "long_walk", "free_activity", "rest",
    )
}

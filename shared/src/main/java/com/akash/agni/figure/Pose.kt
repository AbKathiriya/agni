package com.akash.agni.figure

/** A dumbbell around its grip [c]. [deg] is the direction of the handle: 0 upright, 90 lying. */
data class Dumbbell(val c: Vec, val deg: Float = 90f, val size: Float = 1f)

/** A leg behind the body. The hip is just behind the near hip when [hip] is null. */
data class FarLeg(val kn: Vec, val an: Vec, val foot: Float = 90f, val hip: Vec? = null)

/** An arm behind the body. The shoulder is just behind the near shoulder when [sh] is null. */
data class FarArm(val el: Vec, val ha: Vec, val sh: Vec? = null)

/**
 * One position of the athlete, as joints (see [Vec] for the units and directions).
 *
 * Angles are in degrees, 0 = up and 90 = forward. [lean] is the direction from hip to shoulder, [neck]
 * from shoulder to head, and [tilt] turns the face (0 = upright, looking forward; 90 = looking down).
 * [foot] is the direction from the ankle to the toes.
 */
data class Pose(
    val hip: Vec,
    val kn: Vec,
    val an: Vec,
    val sh: Vec,
    val lean: Float,
    val neck: Float = lean,
    val tilt: Float = 0f,
    val el: Vec? = null,
    val ha: Vec? = null,
    val foot: Float = 90f,
    /** Where the near arm starts, when it is not at [sh]. */
    val sh2: Vec? = null,
    val farLeg: FarLeg? = null,
    val farArm: FarArm? = null,
    val db: Dumbbell? = null,
    val farDb: Dumbbell? = null,
    /** How far the middle of the back bulges backward. 0 is the straight, neutral spine. */
    val round: Float = 0f,
    /** Equipment that moves with the athlete (a cable, a machine lever). Still equipment is [Motion.props]. */
    val props: List<Prop> = emptyList(),
)

/** A piece of equipment: a ready shape, drawn behind the athlete unless [front]. */
class Prop(val shape: Shape, val front: Boolean = false)

/** The part of the figure's space a picture shows, y down: the floor is at y = 0, so [top] is negative. */
data class ViewBox(val left: Float, val top: Float, val width: Float, val height: Float)

/** A common fault, drawn as the position where it shows most. */
data class Mistake(val label: String, val pose: Pose)

/**
 * How one exercise moves. [pose] takes t from 0 (the start position) to 1 (the end of the lift or lowering);
 * the player runs it forward and back. Moves that go round (walking, pedalling) use t as one full cycle
 * and set [loops].
 *
 * The upper body moves are in PosesUpper.kt, which provides
 * `internal object PosesUpper { fun motion(exerciseId: String): Motion? }` for [ExercisePoses].
 */
class Motion(
    val pose: (t: Float) -> Pose,
    val startLabel: String,
    val endLabel: String,
    /** Equipment that does not move. */
    val props: List<Prop> = emptyList(),
    val mistakes: List<Mistake> = emptyList(),
    val viewBox: ViewBox = ViewBox(-55f, -112f, 110f, 118f),
    val loops: Boolean = false,
)

package com.akash.agni.figure

/**
 * What a shape is, so that a theme can color it. "FAR" roles are the limbs behind the body.
 * [outline] is the width of a same-colored stroke that closes hairline seams between overlapping parts.
 */
enum class Role(val outline: Float = 0f) {
    SKIN(.3f), SKIN_FAR(.3f), HAIR, EAR, SLEEVE, TEE, TEE_FAR, SHORT, SHORT_FAR, SOCK, SOCK_FAR,
    SHOE, SHOE_FAR, SOLE, SOLE_FAR, DB_BAR, DB_PLATES, DB_CAPS,
    /** Padding of benches and seats. */
    PAD,
    /** Frames, posts, levers and legs of equipment. */
    METAL,
    /** Boxes, steps and cardio machine bodies. */
    BOX,
    MAT, CABLE, BAND,
}

class Shape(var role: Role, val path: PathData)

/**
 * The shapes of one frame, in drawing order. Keep one per view and pass it to [Figure.draw] to reuse the
 * paths from frame to frame.
 */
class Scene {
    private val pool = ArrayList<Shape>(64)
    private val order = ArrayList<Shape>(64)
    val shapes: List<Shape> get() = order

    fun clear() {
        order.clear()
        used = 0
    }

    private var used = 0

    /** A new, empty path drawn above everything added so far. */
    fun add(role: Role): PathData {
        if (used == pool.size) pool.add(Shape(role, PathData()))
        val s = pool[used++]
        s.role = role
        s.path.reset()
        order.add(s)
        return s.path
    }

    /** Adds a shape that was built before (equipment), without copying it. */
    fun add(shape: Shape) {
        order.add(shape)
    }
}

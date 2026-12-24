package com.akash.agni.form

/**
 * One found body point. x and y are in image heights of the upright picture (so angles are true in any
 * picture shape), y goes down, and [seen] is how sure the detector is that the point is in view (0 to 1).
 */
data class Pt(val x: Float, val y: Float, val seen: Float)

/** All 33 points of one camera frame. [width] is the picture's width divided by its height. */
class BodyFrame(val timeMs: Long, val points: List<Pt>, val width: Float) {
    /** A frame in which nobody was found. */
    val empty: Boolean get() = points.size < Joints.COUNT
}

/** The point numbers that ML Kit and MediaPipe share. The right side is always the left one plus 1. */
object Joints {
    const val COUNT = 33
    const val NOSE = 0
    const val EAR = 7
    const val SHOULDER = 11
    const val ELBOW = 13
    const val WRIST = 15
    const val HIP = 23
    const val KNEE = 25
    const val ANKLE = 27
    const val HEEL = 29
    const val TOE = 31

    /** A point counts as seen from this confidence on. */
    const val SEEN = .5f
}

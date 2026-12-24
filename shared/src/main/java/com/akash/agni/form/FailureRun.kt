package com.akash.agni.form

/**
 * Counts unreadable frames in a row: a few are normal, many mean that the detector is broken, which must
 * not look like an empty picture.
 */
class FailureRun(private val limit: Int = 20) {
    private var run = 0

    /** True once, at the frame that makes the run too long. */
    fun add(readable: Boolean): Boolean {
        run = if (readable) 0 else run + 1
        return run == limit
    }
}

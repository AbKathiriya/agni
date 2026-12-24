package com.akash.agni.figure

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Receives the commands of a [PathData]. The apps implement it on top of their own path classes. */
interface PathSink {
    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun quadTo(cx: Float, cy: Float, x: Float, y: Float)
    fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float)
    fun close()
}

/**
 * A filled path in screen direction (**y down**), stored in two flat arrays so that a frame costs little
 * and a path can be reused. Fill it with the non-zero rule: several parts may overlap in one path.
 */
class PathData {
    private var ops = ByteArray(16)
    private var pts = FloatArray(64)
    private var nOps = 0
    private var nPts = 0

    val isEmpty get() = nOps == 0

    fun reset() {
        nOps = 0
        nPts = 0
    }

    fun moveTo(x: Float, y: Float) {
        op(MOVE)
        add(x, y)
    }

    fun lineTo(x: Float, y: Float) {
        op(LINE)
        add(x, y)
    }

    fun quadTo(cx: Float, cy: Float, x: Float, y: Float) {
        op(QUAD)
        add(cx, cy)
        add(x, y)
    }

    fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) {
        op(CUBIC)
        add(c1x, c1y)
        add(c2x, c2y)
        add(x, y)
    }

    fun close() = op(CLOSE)

    fun replay(sink: PathSink) {
        var i = 0
        for (n in 0 until nOps) {
            when (ops[n]) {
                MOVE -> { sink.moveTo(pts[i], pts[i + 1]); i += 2 }
                LINE -> { sink.lineTo(pts[i], pts[i + 1]); i += 2 }
                QUAD -> { sink.quadTo(pts[i], pts[i + 1], pts[i + 2], pts[i + 3]); i += 4 }
                CUBIC -> { sink.cubicTo(pts[i], pts[i + 1], pts[i + 2], pts[i + 3], pts[i + 4], pts[i + 5]); i += 6 }
                else -> sink.close()
            }
        }
    }

    /** Calls [f] for every point, including control points. A path never leaves the hull of these. */
    fun forEachPoint(f: (x: Float, y: Float) -> Unit) {
        for (i in 0 until nPts step 2) f(pts[i], pts[i + 1])
    }

    /**
     * Adds a circular arc around ([cx], [cy]) as cubics, starting at angle [from] and turning by [sweep]
     * radians (positive is clockwise on screen). The pen must already be at the start point.
     */
    fun arc(cx: Float, cy: Float, r: Float, from: Float, sweep: Float) {
        val n = ceil(abs(sweep) / (PI.toFloat() / 2) - 1e-4f).toInt().coerceAtLeast(1)
        val step = sweep / n
        val k = 4f / 3f * tan(step / 4)
        var a = from
        repeat(n) {
            val b = a + step
            val ca = cos(a)
            val sa = sin(a)
            val cb = cos(b)
            val sb = sin(b)
            cubicTo(
                cx + r * (ca - k * sa), cy + r * (sa + k * ca),
                cx + r * (cb + k * sb), cy + r * (sb - k * cb),
                cx + r * cb, cy + r * sb,
            )
            a = b
        }
    }

    fun circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arc(cx, cy, r, PI.toFloat(), 2 * PI.toFloat())
        close()
    }

    private fun op(o: Byte) {
        if (nOps == ops.size) ops = ops.copyOf(nOps * 2)
        ops[nOps++] = o
    }

    private fun add(x: Float, y: Float) {
        if (nPts + 2 > pts.size) pts = pts.copyOf(pts.size * 2)
        pts[nPts++] = x
        pts[nPts++] = y
    }

    private companion object {
        const val MOVE: Byte = 0
        const val LINE: Byte = 1
        const val QUAD: Byte = 2
        const val CUBIC: Byte = 3
        const val CLOSE: Byte = 4
    }
}

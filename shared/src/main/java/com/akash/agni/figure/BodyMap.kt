package com.akash.agni.figure

import com.akash.agni.data.BodyPart
import com.akash.agni.data.Feel
import com.akash.agni.data.PainSpot

/**
 * The small picture of a body, from the front and from the back, that shows which muscles an exercise works and
 * where it must not hurt. Units: 0 is the top of the head, [HEIGHT] the soles, **y goes down**. Only the right
 * half is written down; the left half is its mirror image.
 */
object BodyMap {
    const val HEIGHT = 198f
    /** Room for one body with its arms and marks. */
    private const val ONE = 100f

    enum class Ink { BODY, MAIN, HELP, SPOT_EDGE, SPOT, CROSS }

    /** One path to fill, or to draw as a line of width [stroke] when that is not 0. */
    class Part(val ink: Ink, val path: PathData, val stroke: Float = 0f)

    class Picture(val width: Float, val height: Float, val parts: List<Part>)

    private enum class Side { FRONT, BACK }

    /**
     * Draws [feel]. A side with nothing to show is left out, so that the other one can be larger. [markScale]
     * makes the pain marks larger, for a picture that is shown small.
     */
    fun draw(feel: Feel, markScale: Float = 1f): Picture {
        val sides = Side.entries.filter { side ->
            feel.main.any { it in muscles(side) } || feel.spots.any { it.side == side }
        }.ifEmpty { listOf(Side.FRONT) }
        val parts = mutableListOf<Part>()
        sides.forEachIndexed { i, side ->
            val x = ONE * (i + .5f)
            // Three paths: in one path the two halves turn opposite ways, and their overlap would be a hole.
            for (s in listOf(1f, -1f)) parts += Part(Ink.BODY, PathData().also { half(OUTLINE, x, s, it) })
            parts += Part(Ink.BODY, PathData().also { half(HEAD, x, 1f, it) })
            for ((ink, set) in listOf(Ink.HELP to feel.helpers - feel.main, Ink.MAIN to feel.main)) {
                val path = PathData()
                set.filter { it in muscles(side) }.forEach { both(SHAPES.getValue(it), x, path) }
                if (!path.isEmpty) parts += Part(ink, path)
            }
            val edge = PathData()
            val dot = PathData()
            val cross = PathData()
            val r = 6.5f * markScale
            val d = 2.7f * markScale
            for (spot in feel.spots.filter { it.side == side }) {
                for (cx in if (spot.x > 0f) listOf(x + spot.x, x - spot.x) else listOf(x + spot.x)) {
                    edge.circle(cx, spot.y, r + 1.6f * markScale)
                    dot.circle(cx, spot.y, r)
                    cross.moveTo(cx - d, spot.y - d)
                    cross.lineTo(cx + d, spot.y + d)
                    cross.moveTo(cx + d, spot.y - d)
                    cross.lineTo(cx - d, spot.y + d)
                }
            }
            if (!dot.isEmpty) {
                parts += Part(Ink.SPOT_EDGE, edge)
                parts += Part(Ink.SPOT, dot)
                parts += Part(Ink.CROSS, cross, 2.2f * markScale)
            }
        }
        return Picture(ONE * sides.size, HEIGHT, parts)
    }

    private val FRONT = setOf(BodyPart.CHEST, BodyPart.SHOULDERS, BodyPart.BICEPS, BodyPart.ABS, BodyPart.OBLIQUES, BodyPart.QUADS)
    private fun muscles(side: Side) = if (side == Side.FRONT) FRONT else BodyPart.entries.toSet() - (FRONT - BodyPart.SHOULDERS)

    private val PainSpot.side get() = when (this) {
        PainSpot.SHOULDER, PainSpot.WRIST, PainSpot.KNEE, PainSpot.CHEST -> Side.FRONT
        PainSpot.NECK, PainSpot.LOWER_BACK, PainSpot.BEHIND_KNEE -> Side.BACK
    }

    /** From the middle of the body; a positive x is marked left and right. */
    private val PainSpot.x get() = when (this) {
        PainSpot.NECK, PainSpot.LOWER_BACK -> 0f
        PainSpot.SHOULDER -> 22.5f
        PainSpot.WRIST -> 36.6f
        PainSpot.KNEE, PainSpot.BEHIND_KNEE -> 12.8f
        // The heart's side, seen from the front.
        PainSpot.CHEST -> -5f
    }

    private val PainSpot.y get() = when (this) {
        PainSpot.NECK -> 29f
        PainSpot.SHOULDER -> 42f
        PainSpot.WRIST -> 101f
        PainSpot.LOWER_BACK -> 90f
        PainSpot.KNEE, PainSpot.BEHIND_KNEE -> 145f
        PainSpot.CHEST -> 52f
    }

    /** One command letter with its numbers. */
    private class Op(val letter: Char, val n: FloatArray)

    /** Reads the few absolute commands that the shapes below use: M, L, C and Z. */
    private fun trace(text: String): List<Op> {
        val words = text.split(' ')
        val out = ArrayList<Op>()
        var i = 0
        while (i < words.size) {
            val letter = words[i++].single()
            val count = when (letter) { 'M', 'L' -> 2; 'C' -> 6; 'Z' -> 0; else -> error("unknown command $letter") }
            out += Op(letter, FloatArray(count) { words[i + it].toFloat() })
            i += count
        }
        return out
    }

    /** Adds the shape and its mirror image around the line x = [cx]. */
    private fun both(shape: List<Op>, cx: Float, to: PathData) {
        half(shape, cx, 1f, to)
        half(shape, cx, -1f, to)
    }

    private fun half(shape: List<Op>, cx: Float, s: Float, to: PathData) = shape.forEach { op ->
        val n = op.n
        when (op.letter) {
            'M' -> to.moveTo(cx + s * n[0], n[1])
            'L' -> to.lineTo(cx + s * n[0], n[1])
            'C' -> to.cubicTo(cx + s * n[0], n[1], cx + s * n[2], n[3], cx + s * n[4], n[5])
            else -> to.close()
        }
    }

    // Declared after the parser's helpers on purpose: they are read when this object is made.
    private val OUTLINE = trace(
        "M -0.5 21 L 5.5 21 C 5.5 27 6 31 9 32.5 C 14 35 22 34.5 25.5 40 C 28.5 45 28.5 52 29.5 58 C 31 66 34 72 35.5 82 C 37 90 38.5 96 39.5 101 C 42.5 105 42.5 111 40 114.5 C 37.5 116 35 111 34.8 104 C 31.5 95 29 88 27.5 80 C 25.5 73 23.2 66 21.8 57 C 21 63 19.5 70 18 77 C 16.8 84 18 90 20 97 C 22 108 21.5 122 19.8 135" +
            " C 18.8 141 19 146 19.5 152 C 20 162 17.5 172 15.8 183 C 15.5 188 17.5 191 19.5 194.5 C 19 198 10.5 198 9 195.5 C 8.4 190 9 187 9 183 C 8 172 6.3 162 6.8 152 C 7 146 6.6 142 6 136 C 4.8 126 3 114 1.2 105 L -0.5 105 Z",
    )
    private val HEAD = trace(
        "M 9 12.5 C 9 18.85 4.97 24 0 24 C -4.97 24 -9 18.85 -9 12.5 C -9 6.15 -4.97 1 0 1 C 4.97 1 9 6.15 9 12.5 Z",
    )
    private const val ARM = "M 22.6 54.5 C 25 53.8 27.8 54.5 28.4 59 C 29.6 65.5 32 70 32.6 76 C 30.5 78.5 28.4 76 27.2 71.5 C 25.2 66 23 60 22.6 54.5 Z"
    private val SHAPES = mapOf(
        BodyPart.CHEST to "M 1 43 C 6 41 14 41 18.6 45 C 20.6 49 20 55 17 58 C 12 62 5 61.5 1 58.5 Z",
        BodyPart.SHOULDERS to "M 19.6 37.6 C 24 38 27.3 43.5 27.8 51.5 C 25 53.5 22.6 51 21 46 C 19.8 43 17.8 40 19.6 37.6 Z",
        BodyPart.BICEPS to ARM,
        BodyPart.TRICEPS to ARM,
        BodyPart.ABS to "M 0.8 62.5 C 4 64 7 64.5 9.6 63.5 C 10.4 73 9.8 85 7.4 95 C 5.4 99.5 3 101.5 0.8 102.5 Z",
        BodyPart.OBLIQUES to "M 11.2 63 C 14 62.5 17 60.8 19.6 59.5 C 19 66 17.4 72.5 16.4 78 C 15.6 85 16.8 91 18 95.5 C 15 98 11.8 98 9.2 97 C 11.4 86 12 74 11.2 63 Z",
        BodyPart.QUADS to "M 3 107.5 C 8 105 14.5 102 19.6 101.5 C 21 113 20.2 125 18.4 135 C 15.4 140 9.6 140 7.8 135 C 6.2 126 4.4 117 3 107.5 Z",
        BodyPart.UPPER_BACK to "M 0.8 33.5 C 5 34.5 9 36 14 37.5 C 17.5 42 16.8 49 13.6 55 C 9.6 62 4.4 68 0.8 74 Z",
        BodyPart.LATS to "M 16 51.5 C 18 51 20.4 53 20.8 57.5 C 20.2 64 18.4 71.5 16.9 78 C 13 82.5 7.4 83.5 3.4 80 C 5.6 71.5 12 64 16 51.5 Z",
        BodyPart.LOWER_BACK to "M 0.8 82.5 C 4 85 9 86.6 13.4 85.6 C 14 90 14.4 93 13 95 C 8.6 95 4.4 96.6 0.8 98.6 Z",
        BodyPart.GLUTES to "M 0.8 101 C 7 96.8 15 95.8 19.4 99 C 21.6 105 21.2 111 18.8 115.5 C 13 119.5 5.4 118.6 1.6 114 Z",
        BodyPart.HAMSTRINGS to "M 3.6 119 C 8 121.8 14.4 121.6 19.8 118.4 C 20.2 127 18.8 134.5 17.4 141 C 13.6 143.4 10.2 143.4 8.2 141 C 6.8 133 4.8 126.5 3.6 119 Z",
        BodyPart.CALVES to "M 8 149.5 C 12 146.5 16 146.5 18.5 150 C 19.4 159 17.6 167 15.6 172.5 C 12.4 174.5 10.2 172.5 9.2 168 C 8 161 7.2 155.5 8 149.5 Z",
    ).mapValues { trace(it.value) }
}

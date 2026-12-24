package com.akash.agni.figure

import java.io.File

/**
 * Writes every motion at t = 0, 0.5 and 1 (and its mistakes) into one SVG.
 * args: output file, then optional exercise ids.
 */
object ContactSheet {
    private val colors = mapOf("rest" to "#CFC6F2", "long_walk" to "#9ED2FF")

    @JvmStatic
    fun main(args: Array<String>) {
        val ids = args.drop(1).ifEmpty { ExercisePoses.ids }
        val cells = ArrayList<SvgSheet.Cell>()
        for (id in ids) {
            val m = ExercisePoses.motion(id) ?: continue
            val bg = colors[id] ?: "#FFB21A"
            val ts = if (m.loops) listOf(0f, .25f, .5f, .75f) else listOf(0f, .5f, 1f)
            val row = ts.map { SvgSheet.Cell("$id t=$it", m.pose(it), m.props, m.viewBox, bg) } +
                m.mistakes.map { SvgSheet.Cell("$id ✗ ${it.label}", it.pose, m.props, m.viewBox, "#F4A28F") }
            cells += row
            repeat((5 - row.size % 5) % 5) { cells += SvgSheet.Cell("", m.pose(0f), m.props, m.viewBox, "#eee") }
        }
        SvgSheet.write(File(args[0]), cells, 5, 300, 300)
    }
}

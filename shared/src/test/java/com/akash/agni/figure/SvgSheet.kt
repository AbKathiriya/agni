package com.akash.agni.figure

import java.io.File
import java.util.Locale

/**
 * A test tool: writes figures into one SVG file, so that a person can look at them. Convert it to PNG with
 * a headless browser.
 */
object SvgSheet {
    class Cell(
        val title: String,
        val pose: Pose,
        val still: List<Prop> = emptyList(),
        val box: ViewBox = ViewBox(-55f, -112f, 110f, 118f),
        val bg: String = "#FFB21A",
        val colors: FigureColors = FigureColors.Default,
    )

    fun d(path: PathData): String = buildString {
        fun n(vararg f: Float) = f.joinToString(" ") { String.format(Locale.ROOT, "%.2f", it) }
        path.replay(object : PathSink {
            override fun moveTo(x: Float, y: Float) { append("M", n(x, y)) }
            override fun lineTo(x: Float, y: Float) { append("L", n(x, y)) }
            override fun quadTo(cx: Float, cy: Float, x: Float, y: Float) { append("Q", n(cx, cy, x, y)) }
            override fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) { append("C", n(c1x, c1y, c2x, c2y, x, y)) }
            override fun close() { append("Z") }
        })
    }

    private fun hex(argb: Int) = String.format("#%06X", argb and 0xFFFFFF)

    fun figure(cell: Cell): String = buildString {
        val scene = Scene()
        Figure.draw(cell.pose, scene, cell.still)
        for (s in scene.shapes) {
            val fill = hex(cell.colors.argb(s.role))
            val stroke = if (s.role.outline > 0) " stroke=\"$fill\" stroke-width=\"${s.role.outline}\"" else ""
            append("<path fill=\"$fill\"$stroke d=\"${d(s.path)}\"/>")
        }
    }

    fun glyph(pose: Pose, color: String = "#1C1646"): String {
        val g = Glyph.draw(pose)
        val line = "fill=\"none\" stroke=\"$color\" stroke-linecap=\"round\" stroke-linejoin=\"round\""
        return "<path $line stroke-width=\"${g.limbWidth}\" d=\"${d(g.limbs)}\"/>" +
            "<circle cx=\"${g.headX}\" cy=\"${g.headY}\" r=\"${g.headRadius}\" fill=\"$color\"/>" +
            if (g.weights.isEmpty) "" else "<path fill=\"none\" stroke=\"$color\" stroke-width=\"${g.weightWidth}\" d=\"${d(g.weights)}\"/>"
    }

    fun write(file: File, cells: List<Cell>, columns: Int, cellWidth: Int = 300, cellHeight: Int = 300) {
        val rows = (cells.size + columns - 1) / columns
        val out = StringBuilder()
        out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${columns * cellWidth}\" height=\"${rows * cellHeight}\" font-family=\"sans-serif\" font-size=\"13\">")
        cells.forEachIndexed { i, c ->
            val x = (i % columns) * cellWidth
            val y = (i / columns) * cellHeight
            val b = c.box
            out.append("<rect x=\"$x\" y=\"$y\" width=\"$cellWidth\" height=\"$cellHeight\" fill=\"${c.bg}\" stroke=\"#fff\"/>")
            out.append("<svg x=\"$x\" y=\"$y\" width=\"$cellWidth\" height=\"$cellHeight\" viewBox=\"${b.left} ${b.top} ${b.width} ${b.height}\">")
            out.append("<path d=\"M${b.left} 0H${b.left + b.width}\" stroke=\"#1C1646\" stroke-width=\".4\"/>")
            out.append(figure(c))
            out.append("</svg><text x=\"${x + 6}\" y=\"${y + 16}\" fill=\"#1C1646\">${c.title}</text>")
        }
        out.append("</svg>")
        file.parentFile?.mkdirs()
        file.writeText(out.toString())
    }
}

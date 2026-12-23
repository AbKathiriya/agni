package com.akash.agni.ui.you

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType

/** What the chart says, for a screen reader. */
fun weightSummary(points: List<WeightPoint>, weight: (Double) -> String): String {
    val first = points.first()
    val last = points.last()
    val count = if (points.size == 1) "1 weigh-in" else "${points.size} weigh-ins"
    return "Weight, $count from ${dateLabel(first.day)} to ${dateLabel(last.day)}. " +
        "14-day average went from ${weight(first.average)} to ${weight(last.average)}."
}

/**
 * One series: a dot per weigh-in and a line through the 14-day averages. The highest and lowest value and the
 * first and last date are written on the chart itself.
 */
@Composable
fun WeightChart(points: List<WeightPoint>, weight: (Double) -> String, modifier: Modifier = Modifier) {
    val c = PosterTheme.colors
    val measurer = rememberTextMeasurer()
    val label = PosterType.caption.copy(color = c.onSheetVariant)
    val spoken = weightSummary(points, weight)
    Canvas(modifier.fillMaxWidth().height(180.dp).semantics { contentDescription = spoken }) {
        val values = points.flatMap { listOf(it.kg, it.average) }
        val low = values.min()
        val high = values.max()
        val top = measurer.measure(weight(high), label)
        val bottom = measurer.measure(weight(low), label)
        val from = measurer.measure(dateLabel(points.first().day), label)
        val to = measurer.measure(dateLabel(points.last().day), label)
        val dot = 4.dp.toPx()
        val inset = dot * 1.5f
        val plotTop = top.size.height + dot
        val plotBottom = size.height - from.size.height - bottom.size.height - dot
        val range = (high - low).takeIf { it > 0.05 } ?: 1.0
        val span = (points.last().day - points.first().day).coerceAtLeast(1)
        fun x(p: WeightPoint) =
            if (points.size == 1) size.width / 2
            else inset + (p.day - points.first().day).toFloat() / span * (size.width - 2 * inset)
        fun y(kg: Double) = plotBottom - ((kg - low) / range).toFloat() * (plotBottom - plotTop)

        drawLine(c.line, Offset(0f, plotTop), Offset(size.width, plotTop), 1.dp.toPx())
        drawLine(c.line, Offset(0f, plotBottom), Offset(size.width, plotBottom), 1.dp.toPx())
        drawText(top, topLeft = Offset(0f, 0f))
        if (high - low > 0.05) drawText(bottom, topLeft = Offset(0f, plotBottom + dot))
        drawText(from, topLeft = Offset(0f, size.height - from.size.height))
        if (points.size > 1) drawText(to, topLeft = Offset(size.width - to.size.width, size.height - to.size.height))

        points.forEach { drawCircle(c.muted, dot, Offset(x(it), y(it.kg))) }
        val path = Path()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p), y(p.average)) else path.lineTo(x(p), y(p.average)) }
        drawPath(path, c.selected, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(c.selected, dot * 1.4f, Offset(x(points.last()), y(points.last().average)))
    }
}

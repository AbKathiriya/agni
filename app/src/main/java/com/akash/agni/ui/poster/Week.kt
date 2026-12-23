package com.akash.agni.ui.poster

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akash.agni.data.DayKind

/** How a day went. Each one has its own shape, so color is not the only sign. */
enum class DayState(val spoken: String) {
    /** Filled with the day's color. */
    DONE("done"),
    /** Outlined. */
    TODAY("today"),
    /** Dashed outline, empty. */
    MISSED("missed"),
    /** Plain tile with a grey figure. */
    UPCOMING("to do"),
}

/**
 * One tile of a day with its stick figure.
 *
 * `DayTile(DayKind.LEGS, DayState.DONE, Modifier.weight(1f), description = "Monday, legs, done")`
 */
@Composable
fun DayTile(
    kind: DayKind,
    state: DayState,
    modifier: Modifier = Modifier,
    height: Dp = 50.dp,
    description: String? = "${kind.label}, ${state.spoken}",
) {
    val c = PosterTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val fill = when (state) {
        DayState.DONE -> kind.hue
        DayState.TODAY, DayState.MISSED -> Color.Transparent
        DayState.UPCOMING -> c.mist
    }
    val figure = when (state) {
        DayState.DONE -> PosterColors.Ink
        DayState.TODAY -> if (c.dark) kind.hue else c.onSheet
        else -> c.muted
    }
    val outline = if (c.dark) kind.hue else c.onSheet
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(fill)
            .then(if (state == DayState.TODAY) Modifier.border(2.5.dp, outline, shape) else Modifier)
            .then(if (state == DayState.MISSED) Modifier.dashed(c.muted) else Modifier)
            .then(if (description == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = description }),
        contentAlignment = Alignment.Center,
    ) {
        if (state != DayState.MISSED) DayGlyph(kind, figure, Modifier.size(minOf(34.dp, height - 12.dp)))
    }
}

private fun Modifier.dashed(color: Color) = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(11.dp.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
    )
}

/** A day of [WeekStrip]: the short [label] under the tile and the full [name] for screen readers. */
@Immutable
data class WeekDay(val label: String, val name: String, val kind: DayKind, val state: DayState)

/**
 * Seven day tiles with their names.
 *
 * `WeekStrip(listOf(WeekDay("Mon", "Monday", DayKind.LEGS, DayState.TODAY), ...))`
 */
@Composable
fun WeekStrip(days: List<WeekDay>, modifier: Modifier = Modifier, onDayClick: ((Int) -> Unit)? = null) {
    val c = PosterTheme.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEachIndexed { i, day ->
            val spoken = "${day.name}, ${day.kind.label}, ${day.state.spoken}"
            Column(
                Modifier
                    .weight(1f)
                    .then(if (onDayClick == null) Modifier else Modifier.clickable { onDayClick(i) })
                    .clearAndSetSemantics {
                        contentDescription = spoken
                        if (onDayClick != null) onClick { onDayClick(i); true }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DayTile(day.kind, day.state, Modifier.fillMaxWidth(), description = null)
                val today = day.state == DayState.TODAY
                Text(
                    day.label,
                    color = c.onSheetVariant,
                    style = PosterType.text(PosterType.caption.fontSize, if (today) 700 else 500, 1.2f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

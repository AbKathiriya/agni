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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        if (state != DayState.MISSED) DayGlyph(kind, figure, Modifier.size(if (height >= 60.dp) 46.dp else height * .68f))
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

/**
 * A day of the week plan as a band of its color. Stack bands in a Column with
 * `verticalArrangement = Arrangement.spacedBy((-24).dp)` so that each one tucks under the next.
 *
 * `DayBand(DayKind.LEGS, "Mon", "Legs and core", "6:40", detail = "45 min, 8 moves.", first = true)`
 */
@Composable
fun DayBand(
    kind: DayKind,
    day: String,
    name: String,
    time: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    first: Boolean = false,
    height: Dp = if (first) 156.dp else 92.dp,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(kind.hue)
            .then(if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(onClick = onClick))
            .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val small = PosterType.text(16.sp, 600, 1f)
        Text(day, Modifier.widthIn(min = 38.dp).padding(top = 9.dp), color = PosterColors.Ink, style = small)
        Column(Modifier.weight(1f)) {
            PosterTitle(name, size = if (first) 44.sp else 31.sp, maxLines = 2, lineHeight = 1f, color = PosterColors.Ink)
            if (detail != null) {
                Text(detail, Modifier.padding(top = 4.dp), color = PosterColors.Ink, style = PosterType.text(16.sp, 500, 1.3f))
            }
        }
        Text(time, Modifier.padding(top = 9.dp), color = PosterColors.Ink, style = small)
    }
}

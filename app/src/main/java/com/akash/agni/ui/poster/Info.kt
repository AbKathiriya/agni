package com.akash.agni.ui.poster

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * One bar per exercise: full when done, half for the current one.
 *
 * `ProgressSegments(current = 2, total = 8)` reads "Move 2 of 8".
 */
@Composable
fun ProgressSegments(
    current: Int,
    total: Int,
    modifier: Modifier = Modifier,
    fraction: Float = .5f,
    color: Color = LocalContentColor.current,
    description: String = "Move $current of $total",
) {
    val track = color.copy(alpha = .25f)
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 1..total) {
            Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(track)) {
                val part = if (i < current) 1f else if (i == current) fraction else 0f
                if (part > 0f) Box(Modifier.fillMaxWidth(part.coerceAtMost(1f)).fillMaxHeight().background(color))
            }
        }
    }
}

/**
 * A rounded bar filled to [progress] (0 to 1). Say what it means in [description].
 *
 * `MeterBar(1120f / 1530, "1,120 of 1,530 kcal eaten", height = 12.dp)`
 */
@Composable
fun MeterBar(
    progress: Float,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    fill: Color = PosterTheme.colors.selected,
    track: Color = PosterTheme.colors.mist,
) {
    val p = progress.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(percent = 50))
            .background(track)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f)
            },
    ) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(percent = 50)).background(fill))
    }
}

/** The thin bar under the rest timer. `RestBar(left = 48, total = 75)` */
@Composable
fun RestBar(left: Int, total: Int, modifier: Modifier = Modifier) {
    MeterBar(
        if (total > 0) left.toFloat() / total else 0f,
        "$left of $total seconds left",
        modifier,
        height = 8.dp,
        fill = PosterColors.Genda,
        track = PosterColors.NightTrack,
    )
}

/** A number with its name: ("44", "minutes"). */
@Immutable
data class Stat(val value: String, val label: String)

/** Big numbers side by side; they wrap when they do not fit. `StatRow(listOf(Stat("44", "minutes"), Stat("19", "sets")))` */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatRow(stats: List<Stat>, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (stat in stats) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(stat.value, style = PosterType.poster(38.sp, 1f))
                Text(stat.label, color = PosterTheme.colors.onSheetVariant, style = PosterType.label)
            }
        }
    }
}

/**
 * A rounded card. Its text takes [contentColor]. Make two side by side with `Modifier.weight(1f)`.
 *
 * `SheetCard(color = PosterTheme.colors.accent, contentColor = PosterTheme.colors.onAccent) { Text(...) }`
 */
@Composable
fun SheetCard(
    modifier: Modifier = Modifier,
    color: Color = PosterTheme.colors.mist,
    contentColor: Color = PosterTheme.colors.onSheet,
    radius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(
            modifier
                .clip(RoundedCornerShape(radius))
                .background(color)
                .then(if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(onClick = onClick))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            content = content,
        )
    }
}

/** A large number on a [SheetCard]: "77.6 kg" and what changed. `StatTile("77.6 kg", "2.4 kg down", Modifier.weight(1f))` */
@Composable
fun StatTile(value: String, detail: String, modifier: Modifier = Modifier) {
    SheetCard(modifier) {
        Text(value, style = PosterType.poster(40.sp, 1f))
        Text(detail, color = PosterTheme.colors.onSheetVariant, style = PosterType.text(16.sp, 500, 1.25f))
    }
}

/**
 * A picture or icon tile, a bold line and a quieter line under it, read as one.
 *
 * `InfoLine("Set 3: 12 reps", "Just right.") { DayTile(DayKind.LEGS, DayState.DONE, Modifier.size(60.dp), 60.dp) }`
 */
@Composable
fun InfoLine(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    detailColor: Color = PosterTheme.colors.onSheetVariant,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = PosterType.text(19.sp, 700, 1.25f))
            if (detail != null) Text(detail, color = detailColor, style = PosterType.detail)
        }
    }
}

/**
 * A line of a list with a hairline under it.
 *
 * `ListRow("Goblet squat", "2 × 10")`, or with a count box: `ListRow("Rotli", "140 kcal", badge = "2")`
 */
@Composable
fun ListRow(
    title: String,
    trailing: String?,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = PosterTheme.colors
    Column(
        modifier.then(
            if (onClick == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(onClick = onClick),
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (onClick == null) 37.dp else 48.dp).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (badge != null) {
                Box(
                    Modifier.widthIn(min = 34.dp).heightIn(min = 34.dp).clip(RoundedCornerShape(10.dp)).background(c.accent),
                    contentAlignment = Alignment.Center,
                ) { Text(badge, color = c.onAccent, style = PosterType.poster(20.sp, 1f)) }
            }
            Text(title, Modifier.weight(1f), style = if (badge == null) PosterType.row else PosterType.strong)
            if (trailing != null) Text(trailing, color = c.onSheetVariant, style = PosterType.row)
        }
        HorizontalDivider(thickness = 1.dp, color = c.line)
    }
}

/** A heading inside a sheet. `SheetHeading("How do you feel?")` */
@Composable
fun SheetHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = PosterType.heading)
}

/**
 * The food line on Today: calories left and the Log food button.
 *
 * `FoodLeftRow("410", onLogFood = openFood)`
 */
@Composable
fun FoodLeftRow(
    amount: String,
    onLogFood: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String = "kcal left today",
    button: String = "Log food",
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = PosterFamily, fontWeight = PosterType.poster(30.sp).fontWeight, fontSize = 30.sp)) {
                    append(amount)
                }
                append(" $caption")
            },
            Modifier.weight(1f),
            style = PosterType.text(17.sp, 500, 1.2f),
        )
        PillButton(button, onLogFood, style = PillStyle.Accent, height = 44.dp, fontSize = 17.sp, padding = 18.dp)
    }
}

package com.akash.agni.wear.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import java.util.Date

/** The dimmed (always-on) state. [tick] counts the system's updates, about one a minute. */
data class Dimmed(val tick: Int = 0, val burnIn: Boolean = false)

/** True while the screen is dimmed: nothing may tick or move then. */
val LocalDimmed = staticCompositionLocalOf { false }

/** Moves of a few dp, one per update, so that no pixel is lit for the whole workout. */
private val Shifts = listOf(0 to 0, 4 to 0, 4 to 4, 0 to 4, -4 to 4, -4 to 0, -4 to -4, 0 to -4)

/** The clock as the watch shows it. */
@Composable
fun rememberClockFormat(): (Long) -> String {
    val context = LocalContext.current
    return { millis -> DateFormat.getTimeFormat(context).format(Date(millis)) }
}

/**
 * The always-on screen: true black, outlined digits, thin gray and white text, no filled shapes and nothing
 * that moves.
 */
@Composable
fun AmbientContent(face: AmbientFace, time: String, dimmed: Dimmed) {
    val (x, y) = if (dimmed.burnIn) Shifts[dimmed.tick % Shifts.size] else 0 to 0
    // Twice the line that shows: the black fill on top hides the inner half, and with it the places where
    // the parts of a letter overlap in the font.
    val outline = Stroke(with(LocalDensity.current) { 3.dp.toPx() })
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screen = maxHeight
        Column(
            Modifier.fillMaxSize().offset(x.dp, y.dp).padding(vertical = screen * .05f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(time, style = WatchType.text(14.sp, 400), color = WatchColors.Dim, maxLines = 1)
            FitText(
                face.label,
                WatchType.text(17.sp, 500),
                Modifier.fillMaxWidth().padding(horizontal = screen * .12f).heightIn(max = screen * .24f),
                Color.White,
                maxLines = 2,
            )
            // Takes what the other lines leave, so a large font shrinks the digits and nothing is cut off.
            Box(Modifier.weight(1f, fill = false).heightIn(max = screen * .3f), contentAlignment = Alignment.Center) {
                val width = Modifier.fillMaxWidth().padding(horizontal = screen * .08f)
                FitText(face.big, WatchType.poster(70.sp).copy(drawStyle = outline), width, Color.White, 22.sp)
                FitText(face.big, WatchType.poster(70.sp), width.clearAndSetSemantics {}, Color.Black, 22.sp)
            }
            face.lines.forEach { line ->
                Box(Modifier.fillMaxWidth().padding(horizontal = screen * .12f), contentAlignment = Alignment.Center) {
                    Text(
                        line,
                        style = WatchType.text(14.sp, 400),
                        color = WatchColors.Dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

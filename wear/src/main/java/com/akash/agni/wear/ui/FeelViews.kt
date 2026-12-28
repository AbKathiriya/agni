package com.akash.agni.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.akash.agni.data.Feel
import com.akash.agni.figure.BodyMap

private val PainRed = Color(0xFFFF8A73)

/** The phone's body picture in the watch's colors. */
@Composable
private fun BodyMapView(feel: Feel, height: Dp) {
    val map = remember(feel) { BodyMap.draw(feel, markScale = 1.2f) }
    val paths = remember(map) { map.parts.map { it to it.path.toPath() } }
    Canvas(Modifier.height(height).width(height * (map.width / map.height))) {
        withTransform({ scale(size.height / map.height, size.height / map.height, Offset.Zero) }) {
            paths.forEach { (part, path) ->
                val color = when (part.ink) {
                    BodyMap.Ink.BODY -> Color(0xFF453E82)
                    BodyMap.Ink.MAIN -> WatchColors.Genda
                    BodyMap.Ink.HELP -> WatchColors.Genda.copy(alpha = .45f)
                    BodyMap.Ink.SPOT_EDGE, BodyMap.Ink.CROSS -> WatchColors.Night
                    BodyMap.Ink.SPOT -> PainRed
                }
                if (part.stroke > 0f) drawPath(path, color, style = Stroke(part.stroke, cap = StrokeCap.Round))
                else drawPath(path, color)
            }
        }
    }
}

/** Where you feel the exercise, and where it must not hurt: one swipe up from the set. */
@Composable
fun FeelBlock(feel: Feel) {
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BodyMapView(feel, 104.dp)
        Text("Feel it here", style = WatchType.text(14.sp, 600), color = WatchColors.Genda)
        Text(feel.feel, style = WatchType.text(16.sp, 700), color = WatchColors.White)
        Text("No pain here", style = WatchType.text(14.sp, 600), color = PainRed)
        Text(feel.noPain, style = WatchType.text(16.sp, 700), color = WatchColors.White)
    }
}

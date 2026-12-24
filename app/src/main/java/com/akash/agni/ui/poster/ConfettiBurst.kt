package com.akash.agni.ui.poster

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/** Where a piece lands, as fractions of the area, with its turn, color and shape. */
private class Piece(val x: Float, val y: Float, val turn: Float, val color: Int, val long: Boolean)

private fun pieces(count: Int): List<Piece> {
    val random = Random(7)
    val out = ArrayList<Piece>(count)
    var i = 0
    while (out.size < count) {
        val x = .03f + random.nextFloat() * .94f
        val y = .22f + random.nextFloat() * .36f
        // Keep the title and the text under it clear.
        if (x < .66f && y < .48f) continue
        out.add(Piece(x, y, random.nextFloat() * 180f, i % 5, i % 3 != 0))
        i++
    }
    return out
}

private val Colors = listOf(PosterColors.Sindoor, PosterColors.Indigo, PosterColors.White, PosterColors.Peacock, PosterColors.Sky)

/**
 * Confetti that bursts once from the athlete and stays where it lands. With animations off it is already
 * landed. Put it in the [PosterScaffold] overlay: `overlay = { ConfettiBurst() }`.
 */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier.fillMaxSize()) {
    val reduced = rememberReducedMotion()
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced) progress.snapTo(1f) else progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val pieces = remember { pieces(32) }
    Canvas(modifier) {
        val p = progress.value
        val start = Offset(size.width * .72f, size.height * .42f)
        for (piece in pieces) {
            val end = Offset(size.width * piece.x, size.height * piece.y)
            // A small hop on the way out.
            val at = Offset(start.x + (end.x - start.x) * p, start.y + (end.y - start.y) * p - 60.dp.toPx() * p * (1 - p))
            val box = Size((if (piece.long) 14 else 9).dp.toPx(), 9.dp.toPx())
            rotate(piece.turn + 360f * (1 - p), at) {
                drawRoundRect(
                    Colors[piece.color],
                    Offset(at.x - box.width / 2, at.y - box.height / 2),
                    box,
                    CornerRadius((if (piece.long) 2 else 5).dp.toPx()),
                )
            }
        }
    }
}

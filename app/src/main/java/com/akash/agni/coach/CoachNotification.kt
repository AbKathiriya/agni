package com.akash.agni.coach

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import com.akash.agni.data.DayKind
import com.akash.agni.figure.Glyph
import com.akash.agni.figure.PathData
import com.akash.agni.figure.PathSink
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterPoses
import com.akash.agni.ui.poster.hue

/** The large icon of an alert: the day's stick figure on the day's color. Drawn without Compose. */
fun dayIcon(kind: DayKind, size: Int = 192): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = kind.hue.toArgb()
    canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * .25f, size * .25f, paint)

    val stick = Glyph.draw(PosterPoses.of(kind))
    val box = PosterPoses.glyphBox(kind)
    val room = size * .76f
    val k = minOf(room / box.width, room / box.height)
    canvas.translate((size - box.width * k) / 2 - box.left * k, (size - box.height * k) / 2 - box.top * k)
    canvas.scale(k, k)
    paint.color = PosterColors.Ink.toArgb()
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.strokeJoin = Paint.Join.ROUND
    paint.strokeWidth = stick.limbWidth
    canvas.drawPath(stick.limbs.toPath(), paint)
    paint.strokeWidth = stick.weightWidth
    canvas.drawPath(stick.weights.toPath(), paint)
    paint.style = Paint.Style.FILL
    canvas.drawCircle(stick.headX, stick.headY, stick.headRadius, paint)
    return bitmap
}

private fun PathData.toPath(): Path {
    val path = Path()
    replay(object : PathSink {
        override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
        override fun quadTo(cx: Float, cy: Float, x: Float, y: Float) = path.quadTo(cx, cy, x, y)
        override fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) =
            path.cubicTo(c1x, c1y, c2x, c2y, x, y)
        override fun close() = path.close()
    })
    return path
}

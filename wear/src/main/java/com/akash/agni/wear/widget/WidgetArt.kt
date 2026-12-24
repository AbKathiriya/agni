package com.akash.agni.wear.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import com.akash.agni.R
import com.akash.agni.wear.ui.WatchColors
import kotlin.math.ceil

/** One line of the widget as a picture, with its size in dp. */
class Piece(val bitmap: Bitmap, val width: Int, val height: Int, val isButton: Boolean = false)

/**
 * The words are drawn here, as pictures: the widget is drawn by the system, which does not have the app's
 * font. Each line shrinks until it fits.
 */
object WidgetArt {
    const val GAP = 3

    /** The lines of [face] for a box of [width] x [height] dp, top to bottom. */
    fun pieces(context: Context, face: Face, width: Int, height: Int): List<Piece> {
        val small = height < 100
        val title = line(context, face.title, width, if (small) 28 else 36, 800, 75f)
        val detail = face.detail.takeIf { it.isNotEmpty() }?.let { line(context, it, width, 20, 700, 100f) }
        val button = face.button?.let {
            val h = if (small) 32 else 40
            line(context, it, width, h, 700, 100f, pill = true)
        }
        return listOfNotNull(title, detail, button)
    }

    private fun line(
        context: Context,
        text: String,
        maxWidth: Int,
        height: Int,
        weight: Int,
        stretch: Float,
        pill: Boolean = false,
    ): Piece {
        val scale = context.resources.displayMetrics.density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = context.resources.getFont(R.font.anek_latin)
            fontVariationSettings = "'wght' $weight, 'wdth' $stretch"
            textAlign = Paint.Align.CENTER
            color = (if (pill) WatchColors.White else WatchColors.Ink).toArgb()
            textSize = height * scale * if (pill) .48f else .86f
        }
        val side = (if (pill) 18 else 4) * scale
        val room = maxWidth * scale - side * 2
        val wanted = paint.measureText(text)
        if (wanted > room) paint.textSize *= room / wanted
        val width = if (pill) {
            minOf(maxWidth, maxOf(96, ceil((paint.measureText(text) + side * 2) / scale).toInt()))
        } else {
            maxWidth
        }
        val bitmap = Bitmap.createBitmap((width * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (pill) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WatchColors.Ink.toArgb() }
            val radius = bitmap.height / 2f
            canvas.drawRoundRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), radius, radius, fill)
        }
        val metrics = paint.fontMetrics
        canvas.drawText(text, bitmap.width / 2f, (bitmap.height - metrics.ascent - metrics.descent) / 2f, paint)
        return Piece(bitmap, width, height, pill)
    }
}

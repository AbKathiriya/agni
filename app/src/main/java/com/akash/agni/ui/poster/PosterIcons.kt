package com.akash.agni.ui.poster

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The icons of the design. `Icon(PosterIcons.Gear, "Settings")`; the tint sets the color. */
object PosterIcons {
    val Today by lazy { stroked("Today", TODAY) }
    val Week by lazy { stroked("Week", WEEK) }
    val Food by lazy { stroked("Food", FOOD) }
    val You by lazy { stroked("You", YOU) }
    internal val TodayOn by lazy { stroked("TodayOn", TODAY, 2.6f) }
    internal val WeekOn by lazy { stroked("WeekOn", WEEK, 2.6f) }
    internal val FoodOn by lazy { stroked("FoodOn", FOOD, 2.6f) }
    internal val YouOn by lazy { stroked("YouOn", YOU, 2.6f) }
    val Gear by lazy {
        stroked("Gear", "M4 7.5h9M18 7.5h2M4 16.5h2M11 16.5h9" + circle(15.5f, 7.5f, 2.5f) + circle(8.5f, 16.5f, 2.5f))
    }
    val Play by lazy { filled("Play", "M8 5.5v13l10.5-6.5z") }
    val Pause by lazy { stroked("Pause", "M9 6v12M15 6v12") }
    val Back by lazy { stroked("Back", "M14.5 5.5L8 12l6.5 6.5") }
    val Close by lazy { stroked("Close", "M6.5 6.5l11 11M17.5 6.5l-11 11") }
    val Minus by lazy { stroked("Minus", "M6 12h12") }
    val Plus by lazy { stroked("Plus", "M6 12h12M12 6v12") }
    val Voice by lazy { stroked("Voice", "M5 10v4h3l4 3.5v-11L8 10zM15.5 9.5a3.5 3.5 0 0 1 0 5M18 7a7 7 0 0 1 0 10") }
    val Heart by lazy { stroked("Heart", "M12 19.5S4.5 15 4.5 9.8A3.9 3.9 0 0 1 12 8a3.9 3.9 0 0 1 7.5 1.8c0 5.2-7.5 9.7-7.5 9.7z", 2.2f) }
    val Check by lazy { stroked("Check", "M5.5 12.5l4.3 4.3 8.7-9.3", 2.4f) }
    val Camera by lazy { stroked("Camera", "M4 8.5h3.5L9 6h6l1.5 2.5H20v10H4z" + circle(12f, 13f, 3.2f)) }
    val Video by lazy {
        stroked("Video", "M5.5 6h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM15.5 10.5l5-2.5v8l-5-2.5")
    }
    val Mic by lazy {
        stroked("Mic", "M12 3.5a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v2.5")
    }

    private const val TODAY = "M12 21c-4 0-6.8-2.7-6.8-6.4 0-3 1.9-4.7 3.3-6.8.5 1.5 1.3 2.2 2.2 2.6C10.4 7.3 11.6 4.7 14 3" +
        "c-.1 3 1.3 4.3 2.7 6 1.2 1.5 2.1 3.1 2.1 5.4C18.8 18.2 16 21 12 21z"
    private const val WEEK = "M4 9v6M7 6.5v11M17 6.5v11M20 9v6M7 12h10"
    private const val FOOD = "M3.5 11.5h17a8.5 8.5 0 0 1-17 0zM8.5 8c0-1.6 1.6-1.6 1.6-3.2M13.5 8c0-1.6 1.6-1.6 1.6-3.2"
    private val YOU = circle(12f, 8f, 4f) + "M4.5 20.5c.8-4 3.7-6 7.5-6s6.7 2 7.5 6"

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun builder(name: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)

    private fun stroked(name: String, d: String, width: Float = 2f) = builder(name).addPath(
        addPathNodes(d),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    private fun filled(name: String, d: String) = builder(name).addPath(addPathNodes(d), fill = SolidColor(Color.Black)).build()
}

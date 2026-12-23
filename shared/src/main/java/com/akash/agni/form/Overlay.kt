package com.akash.agni.form

/**
 * Where a point of the analysed picture is on a view that shows the camera picture fitted inside it.
 * The analysed picture is upright by gravity, [width] by 1. The preview is upright by the screen, which is
 * [turn] degrees (clockwise) further, and the front camera's preview is mirrored.
 */
fun toView(x: Float, y: Float, width: Float, turn: Int, mirrored: Boolean, viewWidth: Float, viewHeight: Float): P {
    var px = x
    var py = y
    var w = width
    var h = 1f
    when ((turn % 360 + 360) % 360) {
        90 -> { px = 1f - y; py = x; w = 1f; h = width }
        180 -> { px = width - x; py = 1f - y }
        270 -> { px = y; py = width - x; w = 1f; h = width }
    }
    if (mirrored) px = w - px
    val scale = minOf(viewWidth / w, viewHeight / h)
    return P((viewWidth - w * scale) / 2 + px * scale, (viewHeight - h * scale) / 2 + py * scale)
}

/** The screen rotation (0 to 3, as android.view.Surface) for a phone held at [degrees] from natural. */
fun rotationFor(degrees: Int): Int = when (degrees) {
    in 45..134 -> 3
    in 135..224 -> 2
    in 225..314 -> 1
    else -> 0
}

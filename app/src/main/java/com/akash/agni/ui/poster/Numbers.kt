package com.akash.agni.ui.poster

import java.text.NumberFormat
import kotlin.math.roundToInt

/** 1530 -> "1,530". */
fun Int.commas(): String = NumberFormat.getIntegerInstance().format(this)
fun Long.commas(): String = NumberFormat.getIntegerInstance().format(this)
fun Double.kcal(): String = roundToInt().commas()

package com.akash.agni.data

import kotlin.math.abs

fun Settings.weight(kg: Double): String = "${weightUnit.fromKg(kg).oneDp()} ${weightUnit.label}"

fun Settings.weightDelta(kg: Double): String {
    val v = weightUnit.fromKg(kg)
    val sign = if (v > 0.05) "+" else if (v < -0.05) "−" else ""
    return "$sign${abs(v).oneDp()} ${weightUnit.label}"
}

fun Settings.length(inches: Double): String = "${lengthUnit.fromIn(inches).oneDp()}${lengthUnit.mark}"

fun Settings.lengthDelta(inches: Double): String {
    val v = lengthUnit.fromIn(inches)
    val sign = if (v > 0.05) "+" else if (v < -0.05) "−" else ""
    return "$sign${abs(v).oneDp()}${lengthUnit.mark}"
}

/** Height in the chosen length unit: cm, or feet and inches. */
fun Settings.height(): String = when (lengthUnit) {
    LengthUnit.CM -> "${heightCm.oneDp()} cm"
    LengthUnit.IN -> {
        val totalIn = heightCm / 2.54
        val ft = (totalIn / 12).toInt()
        "$ft′ ${(totalIn - ft * 12).oneDp()}″"
    }
}

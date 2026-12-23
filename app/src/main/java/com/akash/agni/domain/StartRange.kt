package com.akash.agni.domain

import com.akash.agni.data.StartWeight
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import kotlin.math.floor

/**
 * The guide's first-day pounds as "15 to 25 lb" or "5 to 10 kg": each end is rounded down to a weight that
 * exists in your unit, so that a guess is never heavier than what the guide says.
 */
fun startRange(start: StartWeight, unit: WeightUnit): String {
    fun snap(lb: Int): Double {
        val value = unit.fromKg(WeightUnit.LB.toKg(lb.toDouble()))
        return floor(value / unit.step + 1e-6).coerceAtLeast(1.0) * unit.step
    }
    val low = snap(start.minLb)
    val high = snap(start.maxLb)
    return (if (high > low) "${low.oneDp()} to ${high.oneDp()}" else low.oneDp()) + " ${unit.label}"
}

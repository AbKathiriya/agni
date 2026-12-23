package com.akash.agni.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {

    @Test
    fun weightConverts() {
        assertEquals(44.0924524, WeightUnit.LB.fromKg(20.0), 1e-6)
        assertEquals(20.0, WeightUnit.LB.toKg(WeightUnit.LB.fromKg(20.0)), 1e-9)
        assertEquals(20.0, WeightUnit.KG.fromKg(20.0), 0.0)
    }

    @Test
    fun oneStepIsTheSmallestPlateJumpInKg() {
        assertEquals(2.5, WeightUnit.KG.stepKg, 1e-9)
        assertEquals(5.0, WeightUnit.LB.fromKg(WeightUnit.LB.stepKg), 1e-9)
    }

    @Test
    fun lengthConverts() {
        assertEquals(86.36, LengthUnit.CM.fromIn(34.0), 1e-9)
        assertEquals(34.0, LengthUnit.CM.toIn(86.36), 1e-9)
        assertEquals(34.0, LengthUnit.IN.fromIn(34.0), 0.0)
    }

    @Test
    fun oneDecimalPlaceOnlyWhenNeeded() {
        assertEquals("2", 2.0.oneDp())
        assertEquals("2", 1.96.oneDp())
        assertEquals("2.5", 2.54.oneDp())
        // A weight typed in lb comes back without a long tail.
        assertEquals("25", WeightUnit.LB.fromKg(WeightUnit.LB.toKg(25.0)).oneDp())
    }
}

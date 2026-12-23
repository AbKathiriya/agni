package com.akash.agni.ui

import com.akash.agni.ui.settings.NumberCheck
import com.akash.agni.ui.settings.NumberKind
import org.junit.Assert.assertEquals
import org.junit.Test

class NumberRulesTest {
    private fun reason(kind: NumberKind, text: String) = (kind.check(text) as NumberCheck.Bad).reason

    @Test
    fun aNumberOutOfRangeSaysWhy() {
        assertEquals("Use 14 years or more.", reason(NumberKind.AGE, "3"))
        assertEquals("Use 300 g or less.", reason(NumberKind.PROTEIN_G, "1000"))
        assertEquals("Use 1000 steps or more.", reason(NumberKind.STEPS, "800"))
        assertEquals("Use a whole number.", reason(NumberKind.AGE, "33.5"))
        assertEquals("Type a number.", reason(NumberKind.HEIGHT_CM, "."))
    }

    @Test
    fun goodNumbersPass() {
        assertEquals(NumberCheck.Ok(66.5), NumberKind.HEIGHT_IN.check("66.5"))
        // A target below the floor is allowed here: it is raised when it is saved.
        assertEquals(NumberCheck.Ok(900.0), NumberKind.TARGET_KCAL.check("900"))
        assertEquals(NumberCheck.Ok(0.0), NumberKind.TREAT_KCAL.check("0"))
    }

    @Test
    fun onlyDigitsAndOnePointStay() {
        assertEquals("66.5", NumberKind.clean("66,5"))
        assertEquals("1800", NumberKind.clean("1 800 kcal"))
        assertEquals("1.25", NumberKind.clean("1.2.5"))
    }
}

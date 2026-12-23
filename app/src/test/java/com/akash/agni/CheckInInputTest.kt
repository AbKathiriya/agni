package com.akash.agni

import com.akash.agni.domain.CheckInInput
import com.akash.agni.domain.CheckInInput.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckInInputTest {

    @Test
    fun aCommaIsADecimalSign() {
        assertEquals(79.5, CheckInInput.parse("79,5"))
        assertEquals(79.5, CheckInInput.parse(" 79.5 "))
    }

    @Test
    fun whatIsNotAPositiveNumberIsRefused() =
        listOf("", ".", ",", "0", "1,234.5", "8..0").forEach { assertNull(it, CheckInInput.parse(it)) }

    @Test
    fun saveNeedsAnEntryAndNoBrokenOne() {
        assertFalse(CheckInInput.canSave(listOf("", "", "", "")))
        assertTrue(CheckInInput.canSave(listOf("", "34", "", "")))
        assertFalse(CheckInInput.canSave(listOf("80", "3..4", "", "")))
    }

    @Test
    fun sillyValuesAreQueried() {
        assertEquals(listOf(Field.WEIGHT), CheckInInput.unusual(mapOf(Field.WEIGHT to 8.0)))
        assertEquals(listOf(Field.WEIGHT), CheckInInput.unusual(mapOf(Field.WEIGHT to 800.0)))
        assertEquals(listOf(Field.WAIST), CheckInInput.unusual(mapOf(Field.WAIST to 3.0)))
    }

    @Test
    fun ordinaryAndEmptyValuesAreNot() = assertEquals(
        emptyList<Field>(),
        CheckInInput.unusual(mapOf(Field.WEIGHT to 80.0, Field.WAIST to 34.0, Field.HIPS to 39.0, Field.THIGH to null)),
    )
}

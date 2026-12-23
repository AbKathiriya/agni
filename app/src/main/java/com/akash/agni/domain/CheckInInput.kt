package com.akash.agni.domain

/** What was typed into the check-in: which fields count, and which values look like a slip of the finger. */
object CheckInInput {

    /** A field with the range a grown person can plausibly have, in the stored unit (kg or inches). */
    enum class Field(val label: String, val range: ClosedFloatingPointRange<Double>) {
        WEIGHT("Weight", 35.0..250.0),
        WAIST("Waist", 20.0..70.0),
        HIPS("Hips", 25.0..75.0),
        THIGH("Thigh", 12.0..45.0),
    }

    /** A positive number with a dot or a comma as the decimal sign, or null. */
    fun parse(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    /** Something was entered, and everything that was entered is a number. */
    fun canSave(texts: List<String>): Boolean =
        texts.any { it.isNotBlank() } && texts.all { it.isBlank() || parse(it) != null }

    /** The fields whose value, already in kg or inches, should be checked before saving. */
    fun unusual(values: Map<Field, Double?>): List<Field> =
        Field.entries.filter { f -> values[f]?.let { it !in f.range } == true }
}

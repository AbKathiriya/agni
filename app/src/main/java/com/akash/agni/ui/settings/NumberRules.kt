package com.akash.agni.ui.settings

/** The numbers you can type in Settings, each with the range the app can work with. */
enum class NumberKind(val min: Double, val max: Double, val whole: Boolean, private val unit: String) {
    TARGET_KCAL(0.0, 6000.0, true, "kcal"),
    PROTEIN_G(20.0, 300.0, true, "g"),
    STEPS(1000.0, 50_000.0, true, "steps"),
    TREAT_KCAL(0.0, 3000.0, true, "kcal"),
    HEIGHT_CM(100.0, 250.0, false, "cm"),
    HEIGHT_IN(39.0, 98.0, false, "in"),
    AGE(14.0, 100.0, true, "years"),
    WEIGHT_KG(30.0, 300.0, false, "kg"),
    WEIGHT_LB(66.0, 660.0, false, "lb");

    /** The typed text as a number, or why it can't be used. */
    fun check(text: String): NumberCheck {
        val n = text.trim().toDoubleOrNull()
            ?: return NumberCheck.Bad("Type a number.")
        if (whole && n % 1.0 != 0.0) return NumberCheck.Bad("Use a whole number.")
        if (n < min) return NumberCheck.Bad("Use ${min.toInt()} $unit or more.")
        if (n > max) return NumberCheck.Bad("Use ${max.toInt()} $unit or less.")
        return NumberCheck.Ok(n)
    }

    companion object {
        /** Keeps digits and one decimal point; some keyboards type a comma for it. */
        fun clean(typed: String): String {
            val s = typed.replace(',', '.').filter { it.isDigit() || it == '.' }
            val dot = s.indexOf('.')
            return if (dot < 0) s else s.take(dot + 1) + s.drop(dot + 1).replace(".", "")
        }
    }
}

sealed interface NumberCheck {
    data class Ok(val value: Double) : NumberCheck
    data class Bad(val reason: String) : NumberCheck
}

package com.akash.agni.ui.settings

import com.akash.agni.data.LengthUnit
import com.akash.agni.data.Settings
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.height
import com.akash.agni.data.oneDp
import com.akash.agni.data.weight
import com.akash.agni.domain.DayRules
import com.akash.agni.domain.Targets
import java.text.NumberFormat

/** What Health Connect lets Agni do, as one line and at most one button. */
data class HealthRow(val title: String, val detail: String, val action: HealthAction?)

enum class HealthAction(val label: String) {
    CONNECT("Connect Health Connect"),
    REPAIR("Allow the rest"),
    INSTALL("Install Health Connect"),
    UPDATE("Update Health Connect"),
    MANAGE("Open Health Connect"),
}

enum class HealthState { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

/** [granted] of [wanted] permissions are on. */
fun healthRow(state: HealthState, granted: Int, wanted: Int): HealthRow = when {
    state == HealthState.UNAVAILABLE ->
        HealthRow("Not installed", "Steps, heart rate and weight from your watch come through Health Connect.", HealthAction.INSTALL)
    state == HealthState.NEEDS_UPDATE ->
        HealthRow("Needs an update", "Agni can't read it until Health Connect is updated.", HealthAction.UPDATE)
    granted <= 0 ->
        HealthRow("Not connected", "Allow Agni to read your watch data and save your workouts and meals.", HealthAction.CONNECT)
    granted < wanted -> HealthRow(
        "Partly connected",
        "$granted of $wanted permissions are on. If nothing opens, turn them on inside Health Connect.",
        HealthAction.REPAIR,
    )
    else -> HealthRow(
        "Connected",
        "For watch data, Samsung Health must also share with Health Connect. Check that in its settings.",
        HealthAction.MANAGE,
    )
}

/** Everything Settings shows that comes from the stored settings and your latest weight. */
data class SettingsUi(
    val settings: Settings,
    /** The daily target in use, the same number as on Today. */
    val target: Int,
    /** What the target would be without a number of your own. */
    val calculated: Int,
    val maintenance: Int,
    val floor: Int,
    /** Empty when the target is calculated. */
    val targetText: String,
    val targetNote: String,
    val heightText: String,
    val heightNote: String?,
    val startWeightText: String,
    val paceNote: String,
)

fun settingsUi(s: Settings, weightKg: Double): SettingsUi {
    val calculated = Targets.dailyKcal(s.copy(targetOverride = 0), weightKg)
    val floor = DayRules.floorKcal(s.male)
    val pace = if (s.weightUnit == WeightUnit.LB) "1 lb" else s.weight(0.45)
    return SettingsUi(
        settings = s,
        target = Targets.dailyKcal(s, weightKg),
        calculated = calculated,
        maintenance = Targets.maintenance(s, weightKg),
        floor = floor,
        targetText = if (s.targetOverride > 0) s.targetOverride.toString() else "",
        targetNote = (if (s.targetOverride > 0) "Calculated: ${grouped(calculated)} kcal. Leave empty to use it."
        else "Leave empty to use the calculated ${grouped(calculated)} kcal.") +
            " Agni never goes below ${grouped(floor)} kcal.",
        heightText = if (s.lengthUnit == LengthUnit.CM) s.heightCm.oneDp() else (s.heightCm / 2.54).oneDp(),
        heightNote = if (s.lengthUnit == LengthUnit.IN) s.height() else null,
        startWeightText = s.weightUnit.fromKg(s.startWeightKg).oneDp(),
        paceNote = "500 kcal less each day is about $pace a week.",
    )
}

internal fun grouped(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/** A valid entry of [kind] stored in [s]. The target is raised to the floor; 0 means calculated. */
fun applyNumber(s: Settings, kind: NumberKind, value: Double): Settings = when (kind) {
    NumberKind.TARGET_KCAL -> s.copy(targetOverride = DayRules.fixedTarget(value.toInt(), s.male))
    NumberKind.PROTEIN_G -> s.copy(proteinTarget = value.toInt())
    NumberKind.STEPS -> s.copy(stepGoal = value.toInt())
    NumberKind.TREAT_KCAL -> s.copy(treatKcal = value.toInt())
    NumberKind.HEIGHT_CM -> s.copy(heightCm = value)
    NumberKind.HEIGHT_IN -> s.copy(heightCm = value * 2.54)
    NumberKind.AGE -> s.copy(age = value.toInt())
    NumberKind.WEIGHT_KG -> s.copy(startWeightKg = value)
    NumberKind.WEIGHT_LB -> s.copy(startWeightKg = WeightUnit.LB.toKg(value))
}

package com.akash.agni.ui.you

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.akash.agni.data.LengthUnit
import com.akash.agni.data.Measurement
import com.akash.agni.data.WeightUnit
import com.akash.agni.data.oneDp
import com.akash.agni.domain.CheckInInput
import com.akash.agni.ui.poster.PosterType
import com.akash.agni.ui.week.PickChip

/** A decimal field that also takes a comma, with your last value as a hint. It is never filled in for you. */
@Composable
private fun CheckInField(label: String, value: String, onValueChange: (String) -> Unit, unit: String, last: String?) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) },
        placeholder = last?.let { { Text(it) } },
        supportingText = last?.let { { Text("Last: $it $unit") } },
        suffix = { Text(unit) },
        isError = value.isNotBlank() && CheckInInput.parse(value) == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Today's weight and measurements. Only what you type is saved, and odd values ask again.
 * [onConfirm] gets weight (kg), waist, hips, thigh (inches) and the units used, to remember them.
 */
@Composable
fun CheckInDialog(
    history: List<Measurement>,
    initialWeightUnit: WeightUnit,
    initialLengthUnit: LengthUnit,
    onConfirm: (Double?, Double?, Double?, Double?, WeightUnit, LengthUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    var wu by rememberSaveable { mutableStateOf(initialWeightUnit) }
    var lu by rememberSaveable { mutableStateOf(initialLengthUnit) }
    var weight by rememberSaveable { mutableStateOf("") }
    var waist by rememberSaveable { mutableStateOf("") }
    var hips by rememberSaveable { mutableStateOf("") }
    var thigh by rememberSaveable { mutableStateOf("") }
    // The values you were asked to check; "Save anyway" holds only while they stay the same.
    var checked by rememberSaveable { mutableStateOf<List<Double?>?>(null) }

    // Switching units converts whatever is already typed, so nothing has to be re-entered.
    fun switchWeight(to: WeightUnit) {
        CheckInInput.parse(weight)?.let { weight = to.fromKg(wu.toKg(it)).oneDp() }
        wu = to
    }
    fun switchLength(to: LengthUnit) {
        fun conv(v: String) = CheckInInput.parse(v)?.let { to.fromIn(lu.toIn(it)).oneDp() } ?: v
        waist = conv(waist); hips = conv(hips); thigh = conv(thigh)
        lu = to
    }

    val values = listOf(
        CheckInInput.parse(weight)?.let(wu::toKg),
        CheckInInput.parse(waist)?.let(lu::toIn),
        CheckInInput.parse(hips)?.let(lu::toIn),
        CheckInInput.parse(thigh)?.let(lu::toIn),
    )
    val unusual = CheckInInput.unusual(CheckInInput.Field.entries.zip(values).toMap())
    val asking = checked == values && unusual.isNotEmpty()
    fun lastWeight() = history.lastOrNull { it.weightKg != null }?.weightKg?.let { wu.fromKg(it).oneDp() }
    fun lastLength(pick: (Measurement) -> Double?) = history.mapNotNull(pick).lastOrNull()?.let { lu.fromIn(it).oneDp() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Today's check-in") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fill in only what you measured today.", style = PosterType.detail)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeightUnit.entries.forEach { PickChip(it.label, it == wu, { switchWeight(it) }) }
                }
                CheckInField("Weight", weight, { weight = it }, wu.label, lastWeight())
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LengthUnit.entries.forEach { PickChip(it.label, it == lu, { switchLength(it) }) }
                }
                CheckInField("Waist (at navel)", waist, { waist = it }, lu.label, lastLength { it.waistIn })
                CheckInField("Hips (widest point)", hips, { hips = it }, lu.label, lastLength { it.hipsIn })
                CheckInField("Thigh (widest point)", thigh, { thigh = it }, lu.label, lastLength { it.thighIn })
                if (asking) {
                    Text(
                        "Check this: ${unusual.joinToString(", ") { it.label.lowercase() }} looks unusual. " +
                            "Also check the unit.",
                        color = MaterialTheme.colorScheme.error, style = PosterType.detail,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = CheckInInput.canSave(listOf(weight, waist, hips, thigh)),
                onClick = {
                    // An ArrayList can be saved over a restart.
                    if (unusual.isNotEmpty() && !asking) checked = ArrayList(values)
                    else onConfirm(values[0], values[1], values[2], values[3], wu, lu)
                },
            ) { Text(if (asking) "Save anyway" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

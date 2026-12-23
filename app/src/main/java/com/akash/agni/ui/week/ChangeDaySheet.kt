package com.akash.agni.ui.week

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import java.time.LocalDate
import com.akash.agni.ui.workout.ChangeDaySheet as OldChangeDaySheet

/** Placeholder until the merge: the Week screen's own version of this file replaces it. */
@Composable
fun ChangeDaySheet(date: LocalDate, onDismiss: () -> Unit) {
    val settings by LocalContext.current.container.settings.settings.collectAsStateWithLifecycle(null)
    settings?.let { OldChangeDaySheet(date, it.planOverrides, onDismiss) }
}

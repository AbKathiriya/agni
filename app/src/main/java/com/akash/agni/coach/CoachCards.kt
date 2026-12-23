package com.akash.agni.coach

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.akash.agni.container
import com.akash.agni.data.CoachSettings
import com.akash.agni.ui.poster.PillButton
import com.akash.agni.ui.poster.PillStyle
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Asks once whether you want gym alerts: after your first finished workout, or from the second day. Place it on
 * Today inside a PosterTheme; it draws nothing when there is nothing to ask.
 */
@Composable
fun GymAlertOffer(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val c = context.container
    val scope = rememberCoroutineScope()
    val coach by c.settings.coach.collectAsState(initial = null)
    val done by remember { c.db.workouts().completedCount() }.collectAsState(initial = 0)
    val start by remember { c.settings.settings.map { it.startDay } }.collectAsState(initial = null)
    val day by c.today.date.collectAsState()
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        c.scope.launch { c.coachAlerts.replan() }
    }

    val s = coach ?: return
    val secondDay = start?.let { day.toEpochDay() > it } == true
    if (!shouldOffer(s, done, secondDay)) return
    GymAlertOfferContent(
        onYes = {
            scope.launch { c.settings.updateCoach { it.copy(gymAlerts = true, offerAnswered = true) } }
            val needed = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needed) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onNo = { scope.launch { c.settings.updateCoach { it.copy(offerAnswered = true) } } },
        modifier = modifier,
    )
}

fun shouldOffer(s: CoachSettings, workoutsDone: Int, secondDay: Boolean): Boolean =
    !s.offerAnswered && !s.gymAlerts && (workoutsDone > 0 || secondDay)

@Composable
fun GymAlertOfferContent(onYes: () -> Unit, onNo: () -> Unit, modifier: Modifier = Modifier) {
    Question("Want a reminder 45 minutes before your usual gym time?", "Yes", "Not now", onYes, onNo, modifier)
}

/**
 * After a week of pain: "Is your knee better?", asked once for each report. Place it on Today next to
 * [GymAlertOffer]. The coach keeps avoiding the area until the answer is yes (here or in the settings).
 */
@Composable
fun PainCheck(modifier: Modifier = Modifier) {
    val c = LocalContext.current.applicationContext.container
    val scope = rememberCoroutineScope()
    val coach by c.settings.coach.collectAsState(initial = null)
    val reports by c.pain.active.collectAsState(initial = emptyList())
    val day by c.today.date.collectAsState()
    val asked = coach?.painAsked ?: return
    val due = reports.firstOrNull { day.toEpochDay() - it.day >= PainRules.DOCTOR_DAYS && it.id !in asked } ?: return
    PainCheckContent(
        area = due.area,
        onYes = { scope.launch { c.pain.clear(due.area) } },
        onNo = { scope.launch { c.settings.updateCoach { it.copy(painAsked = it.painAsked + due.id) } } },
        modifier = modifier,
    )
}

@Composable
fun PainCheckContent(area: String, onYes: () -> Unit, onNo: () -> Unit, modifier: Modifier = Modifier) {
    val name = area.replace('_', ' ')
    Question("Is your $name better?", "Yes", "Not yet", onYes, onNo, modifier, "Pain that stays for a week needs a doctor.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(
    title: String,
    yes: String,
    no: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier,
    detail: String? = null,
) {
    val colors = PosterTheme.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.mist).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, color = colors.onSheet, style = PosterType.text(18.sp, 700, 1.25f))
        if (detail != null) Text(detail, color = colors.onSheetVariant, style = PosterType.detail)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(yes, onYes, height = 48.dp, fontSize = 17.sp)
            PillButton(no, onNo, style = PillStyle.Accent, height = 48.dp, fontSize = 17.sp)
        }
    }
}

package com.akash.agni.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.container
import com.akash.agni.form.Move
import com.akash.agni.form.MoveSummary
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.poster.PosterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The "Check my form" action for [exerciseId], or null when the test is off or the move is not one of the six. */
@Composable
fun formCheckAction(exerciseId: String, open: () -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val on by remember { context.container.settings.settings.map { it.cameraCheck } }.collectAsStateWithLifecycle(false)
    return if (on && Move.of(exerciseId) != null) open else null
}

/** The switch in Settings, with what the test has shown so far. */
@Composable
fun CameraCheckSetting() {
    val context = LocalContext.current
    val store = context.container.settings
    val on by remember { store.settings.map { it.cameraCheck } }.collectAsStateWithLifecycle(false)
    val summary by produceState(emptyList<MoveSummary>()) {
        value = withContext(Dispatchers.IO) { checkLog(context).summary() }
    }
    val scope = rememberCoroutineScope()
    CameraCheckSettingContent(on, summary) { wanted -> scope.launch { store.update { it.copy(cameraCheck = wanted) } } }
}

@Composable
fun CameraCheckSettingContent(on: Boolean, summary: List<MoveSummary>, onChange: (Boolean) -> Unit) {
    val soft = PosterTheme.colors.onSheetVariant
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Camera form check (test)", Modifier.weight(1f), style = PosterType.strong)
            Switch(on, onCheckedChange = null)
        }
        Text(
            "Counts reps and looks for large faults in six moves. It is not proven yet: film about five sets of " +
                "each move and answer the two questions after each. Trust it only if the count is within one rep " +
                "and it shows no false alarm. It cannot see a round lower back or pain. No video is saved or sent.",
            color = soft, style = PosterType.detail,
        )
        summary.forEach { s ->
            Text(
                "${s.move.label}: ${s.sets} ${if (s.sets == 1) "set" else "sets"}, " +
                    "count ${if (s.move.hold) "within 3 seconds" else "within one"} in ${s.closeEnough}, " +
                    "${s.falseAlarms} false ${if (s.falseAlarms == 1) "alarm" else "alarms"}.",
                style = PosterType.detail,
            )
        }
    }
}

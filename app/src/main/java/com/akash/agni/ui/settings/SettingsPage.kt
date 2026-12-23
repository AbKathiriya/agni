package com.akash.agni.ui.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.update.UpdateCard

@Composable
fun SettingsPage(nav: AppNav) {
    val vm: SettingsViewModel = viewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val health by vm.health.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val manager = context.container.health
    val permissions = rememberLauncherForActivityResult(manager.permissionContract()) { vm.refreshHealth() }
    // The workout screen's own speaker button stores the same value.
    val coachPrefs = remember { context.getSharedPreferences("coach", Context.MODE_PRIVATE) }
    var voiceOn by remember { mutableStateOf(coachPrefs.getBoolean("voice", true)) }
    // Also after coming back from Health Connect or the Play Store.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshHealth() }

    PosterTheme(DayKind.REST, LocalDark.current) {
        val state = ui ?: return@PosterTheme
        SettingsContent(
            state, health,
            onBack = nav::back,
            onChange = vm::update,
            onHealth = { action ->
                when (action) {
                    HealthAction.CONNECT, HealthAction.REPAIR -> permissions.launch(manager.permissions)
                    HealthAction.INSTALL, HealthAction.UPDATE -> runCatching { context.startActivity(manager.installIntent()) }
                    HealthAction.MANAGE -> runCatching {
                        context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))
                    }
                }
            },
            voiceOn = voiceOn,
            onVoice = { on ->
                voiceOn = on
                coachPrefs.edit().putBoolean("voice", on).apply()
            },
            coach = { CoachSettingsCard() },
            data = { BackupCard() },
            updates = { UpdateCard(manual = true) },
        )
    }
}

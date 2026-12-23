package com.akash.agni

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.data.Settings
import com.akash.agni.data.ThemeMode
import com.akash.agni.ui.AgniNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.theme.AgniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Before the screens: "20 min" on an alert changes today's workout.
        if (savedInstanceState == null) container.coachAlerts.opened(intent)
        val settingsFlow = container.settings.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = Settings())
            val dark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            AgniTheme(settings.themeMode, settings.palette) {
                CompositionLocalProvider(LocalDark provides dark) { AgniNav() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        container.coachAlerts.opened(intent)
    }
}

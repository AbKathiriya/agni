package com.akash.agni

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.data.DayKind
import com.akash.agni.data.ThemeMode
import com.akash.agni.ui.AgniNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.poster.PosterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Before the screens: "20 min" on an alert changes today's workout.
        if (savedInstanceState == null) container.coachAlerts.opened(intent)
        val settingsFlow = container.settings.settings
        var loaded = false
        setContent {
            val stored by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
            val settings = stored ?: return@setContent
            SideEffect { loaded = true }
            val dark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Before any screen, so that a screen's own icon color starts from, and returns to, the app's.
            DisposableEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                window.setBackgroundDrawable(ColorDrawable(if (dark) PosterColors.Ink.toArgb() else Color.WHITE))
                onDispose {}
            }
            // Each screen sets the color of its day; this one is for dialogs that stand outside a screen.
            PosterTheme(DayKind.REST, dark) {
                CompositionLocalProvider(LocalDark provides dark) { AgniNav() }
            }
        }
        holdFirstFrame { loaded }
    }

    /** The splash stays until the chosen theme is read, so that the other one never shows first. */
    private fun holdFirstFrame(ready: () -> Boolean) {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready()) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        container.coachAlerts.opened(intent)
    }
}

package com.akash.agni

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akash.agni.data.ThemeMode
import com.akash.agni.ui.AgniNav
import com.akash.agni.ui.LocalDark
import androidx.compose.ui.graphics.toArgb
import com.akash.agni.ui.poster.PosterColors
import com.akash.agni.ui.theme.AgniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
            AgniTheme(settings.themeMode) {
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
}

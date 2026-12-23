package com.akash.agni.ui.settings

import androidx.compose.runtime.Composable
import com.akash.agni.ui.AppNav


/** Placeholder: shows the old screen until the new design of this one is built. */
@Composable
fun SettingsPage(nav: AppNav) {
    SettingsScreen(onBack = nav::back)
}

package com.akash.agni.ui.you

import androidx.compose.runtime.Composable
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.coach.CoachScreen

/** Placeholder: shows the old screen until the new design of this one is built. */
@Composable
fun TipsScreen(nav: AppNav) {
    CoachScreen(onBack = nav::back)
}

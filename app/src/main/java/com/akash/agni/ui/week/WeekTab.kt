package com.akash.agni.ui.week

import androidx.compose.runtime.Composable
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.OldFrame
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.workout.WorkoutScreen

/** Placeholder: shows the old screen until the new design of this one is built. */
@Composable
fun WeekTab(nav: AppNav) {
    OldFrame(nav, PosterTab.WEEK) { WorkoutScreen(nav.controller) }
}

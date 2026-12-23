package com.akash.agni.ui.player

import androidx.compose.runtime.Composable
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.workout.PlayerScreen

/** Placeholder: shows the old screen until the new design of this one is built. */
@Composable
fun WorkoutPlayer(planValue: String, nav: AppNav) {
    PlayerScreen(workoutId = planValue, onExit = nav::back)
}

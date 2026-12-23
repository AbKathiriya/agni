package com.akash.agni.ui.food

import androidx.compose.runtime.Composable
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.OldFrame
import com.akash.agni.ui.poster.PosterTab


/** Placeholder: shows the old screen until the new design of this one is built. */
@Composable
fun FoodTab(nav: AppNav) {
    OldFrame(nav, PosterTab.FOOD) { FoodScreen() }
}

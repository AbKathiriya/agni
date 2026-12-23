package com.akash.agni.ui.you

import androidx.compose.runtime.Composable
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.OldFrame
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.progress.ProgressScreen

/** Placeholder: shows the old screen until the new design of this one is built. */
@Composable
fun YouTab(nav: AppNav) {
    OldFrame(nav, PosterTab.YOU) { ProgressScreen() }
}

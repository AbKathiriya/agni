package com.akash.agni.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.akash.agni.data.DayKind
import com.akash.agni.ui.poster.PosterNavBar
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme

/** An old screen with the new bottom bar. Delete it with the last old screen. */
@Composable
fun OldFrame(nav: AppNav, tab: PosterTab, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { PosterTheme(DayKind.LEGS, LocalDark.current) { PosterNavBar(tab, nav::tab) } },
    ) { padding -> Box(Modifier.padding(padding)) { content() } }
}

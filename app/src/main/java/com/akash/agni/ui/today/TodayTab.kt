package com.akash.agni.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akash.agni.coach.GymAlertOffer
import com.akash.agni.coach.PainCheck
import com.akash.agni.container
import com.akash.agni.data.DayKind
import com.akash.agni.data.Plan
import com.akash.agni.ui.AppNav
import com.akash.agni.ui.LocalDark
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.poster.PosterTheme
import com.akash.agni.ui.week.LogActivityDialog
import com.akash.agni.update.UpdateCard

/** The first screen: today's workout and why, one button to start it, then food and the week. */
@Composable
fun TodayTab(nav: AppNav) {
    val c = LocalContext.current.container
    val vm: TodayViewModel = viewModel { TodayViewModel(c) }
    val state by vm.state.collectAsStateWithLifecycle()
    val dark = LocalDark.current
    var logging by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    LaunchedEffect(Unit) { vm.refresh() }

    val ui = state
    if (ui == null) {
        PosterTheme(DayKind.LEGS, dark) { Box(Modifier.fillMaxSize().background(PosterTheme.colors.sheet)) }
        return
    }
    TodayContent(
        ui, dark,
        TodayActions(
            primary = {
                when (ui.mode) {
                    TodayMode.WORKOUT, TodayMode.RESUME -> nav.player(ui.planValue)
                    TodayMode.ACTIVITY -> logging = true
                    TodayMode.REST -> nav.tab(PosterTab.WEEK)
                    TodayMode.UNSAVED -> vm.retrySave()
                    TodayMode.DONE -> Unit
                }
            },
            adjust = nav::adjust,
            extraWalk = { nav.player(Plan.inclineWalk.id) },
            saveWorkout = { vm.saveWorkout() },
            discardWorkout = { vm.discardWorkout() },
            logFood = { nav.tab(PosterTab.FOOD) },
            logActivity = { logging = true },
            settings = nav::settings,
            tips = nav::tips,
            tab = { if (it != PosterTab.TODAY) nav.tab(it) },
        ),
        questions = {
            PainCheck()
            GymAlertOffer()
        },
        update = { UpdateCard(manual = false) },
    )
    if (logging) LogActivityDialog(ui.activityName, ui.weightKg, onDismiss = { logging = false })
}

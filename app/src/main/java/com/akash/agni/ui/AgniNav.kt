package com.akash.agni.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akash.agni.container
import com.akash.agni.player.Phase
import com.akash.agni.ui.adjust.AdjustScreen
import com.akash.agni.ui.food.FoodTab
import com.akash.agni.ui.form.FormScreen
import com.akash.agni.ui.guide.GuideScreen
import com.akash.agni.ui.player.WorkoutPlayer
import com.akash.agni.ui.poster.PosterTab
import com.akash.agni.ui.settings.SettingsPage
import com.akash.agni.ui.today.TodayTab
import com.akash.agni.ui.week.WeekTab
import com.akash.agni.ui.you.TipsScreen
import com.akash.agni.ui.you.YouTab
import kotlinx.coroutines.flow.combine

/** Whether the dark theme is on (Settings, or the phone's own setting). Pass it to PosterTheme. */
val LocalDark = staticCompositionLocalOf { false }

/** Every place a screen can go to. Screens get this instead of the controller, so the routes stay in this file. */
@Stable
class AppNav(val controller: NavHostController) {
    /** The bottom bar: each tab keeps its own state and Back returns to Today. */
    fun tab(tab: PosterTab) = controller.navigate(tab.route) {
        popUpTo(controller.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    /** Starts or resumes a workout: `Plan.valueOf(...)` or `TodayPlan.advice.planValue`. */
    fun player(planValue: String) = controller.navigate("player/${Uri.encode(planValue)}") { launchSingleTop = true }
    fun adjust() = controller.navigate("adjust") { launchSingleTop = true }
    /** How to do one exercise, outside a workout. */
    fun guide(exerciseId: String) = controller.navigate("guide/$exerciseId") { launchSingleTop = true }
    /** The camera check of one of its six moves, see ui/form. */
    fun form(exerciseId: String) = controller.navigate("form/$exerciseId") { launchSingleTop = true }
    fun tips() = controller.navigate("tips") { launchSingleTop = true }
    fun settings() = controller.navigate("settings") { launchSingleTop = true }
    /** Only from a screen that is fully there, so that a double tap cannot take away the screen below too. */
    fun back() {
        val resumed = controller.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
        if (resumed && controller.previousBackStackEntry != null) controller.popBackStack()
    }
}

val PosterTab.route: String get() = name.lowercase()

@Composable
fun AgniNav() {
    val controller = rememberNavController()
    val nav = remember(controller) { AppNav(controller) }
    FollowWatch(nav)
    NavHost(controller, startDestination = PosterTab.TODAY.route) {
        composable(PosterTab.TODAY.route) { TodayTab(nav) }
        composable(PosterTab.WEEK.route) { WeekTab(nav) }
        composable(PosterTab.FOOD.route) { FoodTab(nav) }
        composable(PosterTab.YOU.route) { YouTab(nav) }
        composable("adjust") { AdjustScreen(nav) }
        composable("tips") { TipsScreen(nav) }
        composable("settings") { SettingsPage(nav) }
        composable("guide/{id}", listOf(navArgument("id") { type = NavType.StringType })) { e ->
            GuideScreen(e.arguments?.getString("id").orEmpty(), nav)
        }
        composable("form/{id}", listOf(navArgument("id") { type = NavType.StringType })) { e ->
            FormScreen(e.arguments?.getString("id").orEmpty(), nav)
        }
        composable("player/{plan}", listOf(navArgument("plan") { type = NavType.StringType })) { e ->
            WorkoutPlayer(e.arguments?.getString("plan").orEmpty(), nav)
        }
    }
}

/**
 * A workout that starts on the watch opens the player here, once. Only from Today: anywhere else you may be in the
 * middle of something, and Today shows "Resume" when you get back to it.
 */
@Composable
private fun FollowWatch(nav: AppNav) {
    val c = LocalContext.current.container
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(nav, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            combine(c.startedOnWatch, nav.controller.currentBackStackEntryFlow, ::Pair).collect { (startedAt, entry) ->
                if (startedAt == null || entry.destination.route != PosterTab.TODAY.route) return@collect
                c.startedOnWatch.value = null
                val running = c.workout.session.value?.takeIf { it.startedAt == startedAt && it.phase != Phase.DONE }
                if (running != null) nav.player(running.planValue)
            }
        }
    }
}

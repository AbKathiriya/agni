package com.akash.agni.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.akash.agni.ui.theme.Agni
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akash.agni.ui.coach.CoachScreen
import com.akash.agni.ui.food.FoodScreen
import com.akash.agni.ui.progress.ProgressScreen
import com.akash.agni.ui.rewards.RewardsScreen
import com.akash.agni.ui.settings.SettingsScreen
import com.akash.agni.ui.today.TodayScreen
import com.akash.agni.ui.workout.PlayerScreen
import com.akash.agni.ui.workout.WorkoutScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("today", "Today", Icons.Rounded.Home),
    Tab("workout", "Workout", Icons.Rounded.FitnessCenter),
    Tab("food", "Food", Icons.Rounded.Restaurant),
    Tab("progress", "Progress", Icons.Rounded.Insights),
    Tab("rewards", "Rewards", Icons.Rounded.EmojiEvents),
)

fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

fun NavHostController.startWorkout(workoutId: String) = navigate("player/$workoutId")

/** Floating pill bar: the active tab gets a tinted capsule behind its icon. */
@Composable
private fun AgniBottomBar(route: String?, onSelect: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, Agni.colors.cardBorder),
            shadowElevation = if (Agni.colors.dark) 0.dp else 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp).selectableGroup()) {
                tabs.forEach { t ->
                    val selected = route == t.route
                    val pill by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, label = "tab pill",
                    )
                    val tint by animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, label = "tab tint",
                    )
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(t.route) })
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape).background(pill),
                            contentAlignment = Alignment.Center,
                        ) { Icon(t.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
                        Text(t.label, style = MaterialTheme.typography.labelMedium, color = tint, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun AgniNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                AgniBottomBar(route, onSelect = { nav.goTab(it) })
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "today", modifier = Modifier.padding(padding)) {
            composable("today") { TodayScreen(nav) }
            composable("workout") { WorkoutScreen(nav) }
            composable("food") { FoodScreen() }
            composable("progress") { ProgressScreen() }
            composable("rewards") { RewardsScreen() }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            composable("coach") { CoachScreen(onBack = { nav.popBackStack() }) }
            composable(
                "player/{workoutId}",
                arguments = listOf(navArgument("workoutId") { type = NavType.StringType }),
            ) { e ->
                PlayerScreen(
                    workoutId = e.arguments?.getString("workoutId").orEmpty(),
                    onExit = { nav.popBackStack() },
                )
            }
        }
    }
}

package com.akash.agni.coach

import android.app.Application
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The alert buttons open screens through the navigation's deep link extras: check that they reach the route. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CoachLinkTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aPlayerLinkReachesThePlayerRoute() {
        val controller = graph()
        compose.runOnUiThread {
            val intent = Intent().showScreen(CoachAlerts.PLAYER, "activity:Cricket with friends")
            assertTrue(controller.handleDeepLink(intent))
        }
        compose.waitForIdle()
        assertEquals("activity:Cricket with friends", controller.currentBackStackEntry?.arguments?.getString("plan"))
        assertEquals(CoachAlerts.PLAYER, controller.currentBackStackEntry?.destination?.route)
        // Back goes to Today.
        compose.runOnUiThread { controller.popBackStack() }
        compose.waitForIdle()
        assertEquals("today", controller.currentBackStackEntry?.destination?.route)
    }

    @Test
    fun aScreenWithoutArgumentsOpensToo() {
        val controller = graph()
        compose.runOnUiThread { assertTrue(controller.handleDeepLink(Intent().showScreen("settings"))) }
        compose.waitForIdle()
        assertEquals("settings", controller.currentBackStackEntry?.destination?.route)
    }

    private fun graph(): NavHostController {
        lateinit var controller: NavHostController
        compose.setContent {
            controller = rememberNavController()
            NavHost(controller, startDestination = "today") {
                composable("today") { Text("today") }
                composable("settings") { Text("settings") }
                composable("player/{plan}") { Text("player") }
            }
        }
        compose.waitForIdle()
        return controller
    }
}

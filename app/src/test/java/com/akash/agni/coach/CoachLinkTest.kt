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

/** The alert buttons open screens through the navigation's own links: check that such a link reaches the route. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CoachLinkTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aPlayerLinkReachesThePlayerRoute() {
        lateinit var controller: NavHostController
        compose.setContent {
            controller = rememberNavController()
            NavHost(controller, startDestination = "today") {
                composable("today") { Text("today") }
                composable("player/{plan}") { Text("player") }
            }
        }
        compose.runOnUiThread {
            val link = Intent(Intent.ACTION_DEFAULT, CoachAlerts.playerUri("activity:Cricket with friends"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            assertTrue(controller.handleDeepLink(link))
        }
        compose.waitForIdle()
        assertEquals("activity:Cricket with friends", controller.currentBackStackEntry?.arguments?.getString("plan"))
    }
}

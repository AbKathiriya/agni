package com.akash.agni.ui

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.akash.agni.health.HEALTH_DATA_USES
import com.akash.agni.health.HealthConnectManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class RationaleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val explained = HEALTH_DATA_USES.flatMap { it.permissions }.toSet()

    @Test
    fun everyHealthPermissionOfTheAppIsExplained() {
        val declared = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().filter { it.startsWith("android.permission.health.") }.toSet()
        assertEquals(declared, explained)
        val manager = HealthConnectManager(context)
        // The background read is asked for together with sleep.
        val background = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
        assertEquals(manager.permissions + manager.sleepPermission + background, explained)
    }
}

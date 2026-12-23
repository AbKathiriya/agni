package com.akash.agni.wear.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.akash.agni.wear.workout.Ask
import com.akash.agni.wear.workout.ExerciseTracker
import com.akash.agni.wear.workout.Owner
import com.akash.agni.wear.workout.WorkoutService
import com.akash.agni.wear.workout.askFor
import kotlinx.coroutines.launch

/** A workout about to run: a new one for [planValue], or the stored one when it is null. */
data class StartRequest(val planValue: String?)

private class Sensor(val permission: String, val reason: String)

private val sensors = listOf(
    Sensor(Manifest.permission.BODY_SENSORS, "Sensor access is needed for your heart rate."),
    Sensor(Manifest.permission.ACTIVITY_RECOGNITION, "Activity access is needed for calories."),
)

private fun preferences(context: Context) = context.getSharedPreferences("permissions", Context.MODE_PRIVATE)

private fun ask(context: Context, permission: String): Ask = askFor(
    granted = WorkoutService.has(context, permission),
    askedBefore = preferences(context).getBoolean(permission, false),
    showsRationale = (context as? Activity)?.shouldShowRequestPermissionRationale(permission) == true,
)

private fun launchWorkout(context: Context, request: StartRequest, measure: Boolean, takeOver: Boolean) {
    val plan = request.planValue
    if (plan == null) WorkoutService.resume(context, measure, takeOver)
    else WorkoutService.start(context, plan, measure, takeOver)
}

/**
 * The questions before a workout runs: a missing permission (only that one, with the reason), then whether
 * another app is recording. [onDone] closes these screens, after starting or on a swipe back.
 */
@Composable
fun Preflight(request: StartRequest, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var passedPermissions by remember { mutableStateOf(sensors.all { WorkoutService.has(context, it.permission) }) }
    var otherApp by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var recheck by remember { mutableIntStateOf(0) }

    fun checkOwner() {
        android.util.Log.i("AGNIDBG", "checkOwner checking=$checking")
        passedPermissions = true
        if (checking) return
        checking = true
        scope.launch {
            android.util.Log.i("AGNIDBG", "asking owner, can=${WorkoutService.canMeasure(context)}")
            val owner = if (WorkoutService.canMeasure(context)) ExerciseTracker.owner(context) else null
            android.util.Log.i("AGNIDBG", "owner=$owner")
            if (owner == Owner.OTHER) {
                otherApp = true
            } else {
                launchWorkout(context, request, measure = true, takeOver = false)
                onDone()
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        android.util.Log.i("AGNIDBG", "result $it")
        recheck++
        if (sensors.all { WorkoutService.has(context, it.permission) }) checkOwner()
    }
    // At once if everything is granted, and again when he comes back from the app settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        recheck++
        if (passedPermissions || sensors.all { WorkoutService.has(context, it.permission) }) checkOwner()
    }
    BackHandler(onBack = onDone)
    android.util.Log.i("AGNIDBG", "preflight passed=$passedPermissions checking=$checking other=$otherApp " + sensors.map { WorkoutService.has(context, it.permission) })

    if (otherApp) {
        AskScreen("Samsung Health is recording. Stop it and use Agni?") {
            Choice("Use Agni", primary = true) {
                launchWorkout(context, request, measure = true, takeOver = true)
                onDone()
            }
            Choice("Go on without heart rate") {
                launchWorkout(context, request, measure = false, takeOver = false)
                onDone()
            }
        }
    } else if (!passedPermissions) {
        val missing = remember(recheck) { sensors.filter { !WorkoutService.has(context, it.permission) } }
        val blocked = remember(recheck) { missing.isNotEmpty() && missing.all { ask(context, it.permission) == Ask.SETTINGS } }
        AskScreen(missing.joinToString(" ") { it.reason } + if (blocked) " Allow it in the app settings." else "") {
            Choice(if (blocked) "Open settings" else "Allow", primary = true) {
                if (blocked) {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                } else {
                    val wanted = missing.map { it.permission }.toMutableList()
                    wanted.forEach { preferences(context).edit().putBoolean(it, true).apply() }
                    // For the ongoing workout on the watch face.
                    if (Build.VERSION.SDK_INT >= 33 && !WorkoutService.has(context, Manifest.permission.POST_NOTIFICATIONS)) {
                        wanted += Manifest.permission.POST_NOTIFICATIONS
                    }
                    launcher.launch(wanted.toTypedArray())
                }
            }
            Choice("Go on without it") { checkOwner() }
        }
    }
}

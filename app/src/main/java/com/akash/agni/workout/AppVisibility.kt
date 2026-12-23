package com.akash.agni.workout

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** Tells [onChange] whether any screen of the app is visible. A rotation does not count as leaving. */
class AppVisibility(private val onChange: (Boolean) -> Unit) : Application.ActivityLifecycleCallbacks {
    private var started = 0
    private var rotating = false

    override fun onActivityStarted(activity: Activity) {
        started++
        if (started == 1 && !rotating) onChange(true)
        rotating = false
    }

    override fun onActivityStopped(activity: Activity) {
        started--
        rotating = activity.isChangingConfigurations
        if (started == 0 && !rotating) onChange(false)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

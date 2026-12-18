package com.akash.agni.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import com.akash.agni.wear.ui.AgniWearApp

class MainActivity : ComponentActivity() {

    /** Bumped when the ongoing-workout icon reopens the app, so it jumps back to the player. */
    private val reopened = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AgniWearApp(reopened.intValue) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reopened.intValue++
    }
}

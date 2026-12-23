package com.akash.agni.widget

import android.app.Activity
import android.os.Bundle
import com.akash.agni.container
import com.akash.agni.player.Phase

/**
 * Behind the Start and Resume buttons. It has no screen: it reads the running workout and opens the player,
 * because a widget can be older than what runs now.
 */
class WidgetStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = container
        val running = c.workout.session.value?.takeIf { it.phase != Phase.DONE }?.planValue
        startActivity(afterStartTap(this, intent, c.today.now().toEpochDay(), running))
        finish()
    }
}

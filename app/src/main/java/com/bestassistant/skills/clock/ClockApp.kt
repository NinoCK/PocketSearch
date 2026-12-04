package com.bestassistant.skills.clock

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/**
 * What the phone's clock app does when asked by another app. Setting alarms and timers works
 * everywhere; turning them off doesn't.
 */
interface ClockApp {
    /** Turns off and snoozes alarms. */
    val controlsAlarms: Boolean

    /** Stops a ringing timer. */
    val stopsTimers: Boolean
}

/** The clock app installed on this phone. */
class InstalledClockApp(private val context: () -> Context) : ClockApp {

    override val controlsAlarms: Boolean get() = handler(AlarmClock.ACTION_DISMISS_ALARM).let { it != null && it != XIAOMI }

    override val stopsTimers: Boolean get() = handler(AlarmClock.ACTION_DISMISS_TIMER) != null

    /** The activity that takes [action]. */
    private fun handler(action: String): String? =
        runCatching { context().packageManager.resolveActivity(Intent(action), 0)?.activityInfo?.name }.getOrNull()

    private companion object {
        /**
         * Xiaomi's clock takes the requests to turn off and snooze alarms, but only opens itself.
         * Its own "miui.intent.action.DISMISS_TIMER" isn't a way out: with a timer running, it
         * leaves the clock's saved state unreadable.
         */
        const val XIAOMI = "com.android.deskclock.HandleSetAlarmActivity"
    }
}

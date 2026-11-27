package com.bestassistant.run

import android.Manifest
import android.os.Build
import com.bestassistant.commands.Command

/**
 * What a command needs to be allowed and isn't yet: location for the car and "where I am",
 * notifications for reminders, the calendar, the call history. [granted] says whether a permission
 * has been given; [routineSteps] are a routine's steps, understood; [sdk] is the Android version.
 */
class CommandPermissions(
    private val granted: (String) -> Boolean,
    private val routineSteps: (String) -> List<Command>,
    private val sdk: Int,
) {

    /** The permissions to ask for before running [command]; a routine asks for all its steps need at once. */
    fun missing(command: Command): List<String> = buildList {
        if (command is Command.Routine) {
            // Not into routines it runs in turn: those ask for themselves.
            routineSteps(command.name).filter { it !is Command.Routine }.flatMap(::missing).distinct().let(::addAll)
            return@buildList
        }
        if (command.needsCalendar) {
            if (!granted(Manifest.permission.READ_CALENDAR)) add(Manifest.permission.READ_CALENDAR)
            if (command is Command.AddEvent && !granted(Manifest.permission.WRITE_CALENDAR)) add(Manifest.permission.WRITE_CALENDAR)
        }
        if (command.needsCallLog && !granted(Manifest.permission.READ_CALL_LOG)) add(Manifest.permission.READ_CALL_LOG)
        // Exact location is asked for, but approximate will do (the reply then says how rough the spot is).
        if (command.needsLocation && !granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (command is Command.Remind && sdk >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

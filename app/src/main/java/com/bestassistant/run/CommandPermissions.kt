package com.bestassistant.run

import android.Manifest
import android.os.Build
import com.bestassistant.commands.Command
import com.bestassistant.skills.Requirement

/**
 * What a command needs to be allowed and isn't yet: location for the car and "where I am",
 * notifications for reminders, the calendar, the call history. [granted] says whether a permission
 * has been given; [routineSteps] are a routine's steps, understood; [sdk] is the Android version;
 * [needs] is what a command's skill says it needs.
 */
class CommandPermissions(
    private val granted: (String) -> Boolean,
    private val routineSteps: (String) -> List<Command>,
    private val sdk: Int,
    private val needs: (Command) -> Set<Requirement>,
) {

    /** The permissions to ask for before running [command]; a routine asks for all its steps need at once. */
    fun missing(command: Command): List<String> = buildList {
        if (command is Command.Routine) {
            // Not into routines it runs in turn: those ask for themselves.
            routineSteps(command.name).filter { it !is Command.Routine }.flatMap(::missing).distinct().let(::addAll)
            return@buildList
        }
        val needed = needs(command)
        if (Requirement.CALENDAR_READ in needed) {
            if (!granted(Manifest.permission.READ_CALENDAR)) add(Manifest.permission.READ_CALENDAR)
            if (Requirement.CALENDAR_WRITE in needed && !granted(Manifest.permission.WRITE_CALENDAR)) add(Manifest.permission.WRITE_CALENDAR)
        }
        if (Requirement.CALL_LOG in needed && !granted(Manifest.permission.READ_CALL_LOG)) add(Manifest.permission.READ_CALL_LOG)
        // Where an exact place matters it's asked for even when approximate location is allowed (Android
        // stops asking once it's been turned down twice), and approximate still does: the reply says how rough it is.
        if (Requirement.PRECISE_LOCATION in needed && !granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        } else if (Requirement.LOCATION in needed && !granted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Requirement.NOTIFICATIONS in needed && sdk >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

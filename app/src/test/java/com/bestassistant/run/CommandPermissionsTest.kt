package com.bestassistant.run

import android.Manifest
import com.bestassistant.commands.Command
import com.bestassistant.commands.ReminderTime
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.SkillRegistry
import com.bestassistant.skills.builtInSkills
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CommandPermissionsTest {

    private val today = LocalDate.of(2026, 10, 17)

    private fun permissions(
        granted: Set<String> = emptySet(),
        sdk: Int = 34,
        routines: Map<String, List<Command>> = emptyMap(),
    ) = CommandPermissions(granted = { it in granted }, routineSteps = { routines[it].orEmpty() }, sdk = sdk, needs = skills::needs)

    private val skills = SkillRegistry(builtInSkills(FakeHost()))

    @Test
    fun addEventNeedsReadAndWriteCalendar() {
        val add = Command.AddEvent("Dentist", null)
        assertEquals(listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), permissions().missing(add))
        assertEquals(listOf(Manifest.permission.WRITE_CALENDAR), permissions(granted = setOf(Manifest.permission.READ_CALENDAR)).missing(add))
        // Reading the agenda needs only reading.
        assertEquals(listOf(Manifest.permission.READ_CALENDAR), permissions().missing(Command.Agenda(today)))
    }

    @Test
    fun remindNeedsNotificationsFromAndroid13() {
        val remind = Command.Remind("call mom", ReminderTime.At(today, 18, 0))
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), permissions(sdk = 33).missing(remind))
        assertEquals(emptyList<String>(), permissions(sdk = 32).missing(remind))
        assertEquals(emptyList<String>(), permissions(granted = setOf(Manifest.permission.POST_NOTIFICATIONS), sdk = 33).missing(remind))
    }

    @Test
    fun locationAsksForExactAndApproximate() {
        val both = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(both, permissions().missing(Command.SaveParking))
        // Approximate is enough: nothing more is asked for.
        assertEquals(emptyList<String>(), permissions(granted = setOf(Manifest.permission.ACCESS_COARSE_LOCATION)).missing(Command.SaveParking))
    }

    @Test
    fun callHistoryNeedsTheCallLog() {
        assertEquals(listOf(Manifest.permission.READ_CALL_LOG), permissions().missing(Command.MissedCalls))
    }

    @Test
    fun commandsThatNeedNothingAskForNothing() {
        assertEquals(emptyList<String>(), permissions().missing(Command.ShowAlarms))
        assertEquals(emptyList<String>(), permissions().missing(Command.Routine("nothing here")))
    }

    @Test
    fun routineAsksForTheUnionOfItsSteps() {
        val routines = mapOf(
            "good morning" to listOf(Command.Agenda(today), Command.NextEvent, Command.MissedCalls, Command.Routine("leaving")),
            // Only run from inside another routine: not asked for up front.
            "leaving" to listOf(Command.SaveParking),
        )
        val missing = permissions(routines = routines).missing(Command.Routine("good morning"))
        assertEquals(listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.READ_CALL_LOG), missing)
    }
}

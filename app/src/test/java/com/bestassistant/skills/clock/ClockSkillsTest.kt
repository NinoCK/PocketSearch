package com.bestassistant.skills.clock

import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.Command
import com.bestassistant.integration.Step
import com.bestassistant.skills.FakeHost
import com.bestassistant.skills.MORNING
import com.bestassistant.skills.assertPhrases
import com.bestassistant.skills.assertSearches
import com.bestassistant.skills.replyTo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class ClockSkillsTest {

    private class FakeClockApp(works: Boolean) : ClockApp {
        override val controlsAlarms = works
        override val stopsTimers = works
    }

    private val clock = ClockSkills(FakeHost(), FakeClockApp(works = true)) { MORNING }

    @Test
    fun phrases() = assertPhrases(
        clock.all,
        mapOf(
            "set an alarm for 7:30 am" to Command.SetAlarm(7, 30),
            "alarm 7:30pm" to Command.SetAlarm(19, 30),
            "hey, could you wake me up at six tomorrow morning please?" to Command.SetAlarm(6, 0),
            "alarm 7" to Command.SetAlarm(19, 0),
            "alarm in 30 minutes" to Command.SetAlarm(8, 45),
            "set an alarm for 6am called gym" to Command.SetAlarm(6, 0, "gym"),
            "alarms" to Command.ShowAlarms,
            "show my alarms" to Command.ShowAlarms,
            "timer 5 min" to Command.SetTimer(300),
            "ok pocket, set a timer for 5 minutes" to Command.SetTimer(300),
            "set a timer for 1 hour and 30 minutes" to Command.SetTimer(5400),
            "set a timer for twenty-five minutes" to Command.SetTimer(1500),
            "10 minute pasta timer" to Command.SetTimer(600, "pasta"),
            "timer" to Command.ShowTimers,
            "timers" to Command.ShowTimers,
            "cancel my 7am alarm" to Command.DismissAlarm(AlarmTarget.At(7, 0, false)),
            "turn off the 7:30 pm alarm" to Command.DismissAlarm(AlarmTarget.At(19, 30, true)),
            "delete my 6 o'clock alarm" to Command.DismissAlarm(AlarmTarget.At(6, 0, null)),
            "cancel all alarms" to Command.DismissAlarm(AlarmTarget.All),
            "cancel tomorrow's alarm" to Command.DismissAlarm(AlarmTarget.Next),
            "stop the alarm" to Command.DismissAlarm(AlarmTarget.Ringing),
            "cancel my gym alarm" to Command.DismissAlarm(AlarmTarget.Labeled("gym")),
            "snooze" to Command.SnoozeAlarm(),
            "snooze five minutes" to Command.SnoozeAlarm(5),
            "stop the timer" to Command.StopTimer,
            "cancel my timer" to Command.StopTimer,
        ),
    )

    @Test
    fun nearMisses() = assertSearches("alarm clock", "fire alarm", "screen time")

    private fun reply(command: Command) = clock.all.first { it.type.isInstance(command) }.replyTo(command)

    @Test
    fun replies() {
        // At 08:15, 7:30 is tomorrow morning.
        assertEquals("Affirmative. Your alarm is set for 7:30, which is 23 hours and 15 minutes from now.", reply(Command.SetAlarm(7, 30)))
        assertEquals("Affirmative. Your gym alarm is set for 9:00, which is 45 minutes from now.", reply(Command.SetAlarm(9, 0, "gym")))
        assertEquals("Affirmative. Your alarm is set for 7:00 every Monday.", reply(Command.SetAlarm(7, 0, days = setOf(DayOfWeek.MONDAY))))
        assertEquals(
            "Affirmative. Your gym alarm is set for 7:00 every Tuesday and Thursday.",
            reply(Command.SetAlarm(7, 0, "gym", setOf(DayOfWeek.THURSDAY, DayOfWeek.TUESDAY))),
        )
        assertEquals("Affirmative. Your alarm is set for 7:00 every day.", reply(Command.SetAlarm(7, 0, days = DayOfWeek.entries.toSet())))
        assertEquals(
            "Affirmative. Your alarm is set for 7:00 every Monday. It repeats weekly until you turn it off.",
            reply(Command.SetAlarm(7, 0, days = setOf(DayOfWeek.MONDAY), once = true)),
        )
        assertEquals("Here are your alarms.", reply(Command.ShowAlarms))
        assertEquals("Timer engaged: 1 hour and 30 minutes, counting down now.", reply(Command.SetTimer(5400)))
        assertEquals("Your pasta timer is set for 10 minutes. Counting down now.", reply(Command.SetTimer(600, "pasta")))
        assertEquals("Here are your timers.", reply(Command.ShowTimers))
        assertEquals("Turning off the alarm. Good morning.", reply(Command.DismissAlarm(AlarmTarget.Ringing)))
        assertEquals("Turning off your next alarm.", reply(Command.DismissAlarm(AlarmTarget.Next)))
        assertEquals("Turning off all of your alarms.", reply(Command.DismissAlarm(AlarmTarget.All)))
        assertEquals("Turning off your 19:30 alarm.", reply(Command.DismissAlarm(AlarmTarget.At(19, 30, true))))
        assertEquals("Turning off your 6:00 alarm.", reply(Command.DismissAlarm(AlarmTarget.At(6, 0, null))))
        assertEquals("Turning off your gym alarm.", reply(Command.DismissAlarm(AlarmTarget.Labeled("gym"))))
        assertEquals("Snoozing. A few more minutes of rest.", reply(Command.SnoozeAlarm()))
        assertEquals("Snoozing for 10 minutes.", reply(Command.SnoozeAlarm(10)))
        assertEquals("Stopping the timer.", reply(Command.StopTimer))
    }

    /** Xiaomi's clock: nothing is claimed to be turned off, snoozed or stopped. */
    @Test
    fun clockAppThatOnlyOpens() {
        val skills = ClockSkills(FakeHost(), FakeClockApp(works = false)) { MORNING }
        val steps = listOf(
            skills.dismissAlarm.plan(Command.DismissAlarm(AlarmTarget.At(7, 0, false)), null),
            skills.snoozeAlarm.plan(Command.SnoozeAlarm(10), null),
            skills.stopTimer.plan(Command.StopTimer, null),
        ).map { it as Step.Launch }
        assertEquals(
            listOf(
                "Your clock app doesn't let me turn alarms off. Here they are.",
                "Your clock app doesn't let me snooze alarms. Here they are.",
                "Your clock app doesn't let me stop timers. Here they are.",
            ),
            steps.map { it.spoken },
        )
        assertEquals(listOf(null, null, null), steps.map { it.confirmation })
    }

    @Test
    fun confirmations() {
        val words = clock.words
        assertEquals("Alarm set for 7:30", words.alarmSet(Command.SetAlarm(7, 30)))
        assertEquals("Alarm set for 7:30 on weekdays", words.alarmSet(Command.SetAlarm(7, 30, days = DayOfWeek.entries.take(5).toSet())))
        assertEquals("Timer set for 1 h 30 min", words.timerSet(Command.SetTimer(5400)))
        // As said ("7:00") when the user didn't say which; else on the phone's clock.
        assertEquals("7:00", alarmTime(AlarmTarget.At(7, 0, null)) { _, _ -> "never asked" })
        assertEquals("Turning off the 19:30 alarm", words.dismissed(AlarmTarget.At(19, 30, true)))
    }
}

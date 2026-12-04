package com.bestassistant.skills.clock

import android.content.Intent
import android.provider.AlarmClock
import com.bestassistant.commands.AlarmTarget
import com.bestassistant.commands.Command
import com.bestassistant.commands.match.ClockMatchers
import com.bestassistant.integration.Step
import com.bestassistant.skills.Skill
import com.bestassistant.skills.SkillHost
import com.bestassistant.skills.skillOf
import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * Alarms and timers, through the intents the clock app understands (AlarmClock): set, show,
 * turn off, snooze and stop. The clock app does the work; PocketSearch confirms.
 */
class ClockSkills(
    host: SkillHost,
    private val clockApp: ClockApp = InstalledClockApp { host.app },
    now: () -> LocalDateTime = LocalDateTime::now,
) {

    val words = ClockWords(host, now)

    val dismissAlarm = skillOf<Command.DismissAlarm>(
        "dismiss_alarm",
        matchers = listOf(ClockMatchers.clockControls),
        reply = { c, _ -> words.dismissReply(c.target) },
    ) { c, _ -> if (clockApp.controlsAlarms) dismiss(c.target) else alarmsByHand(words.cantTurnOff()) }

    val snoozeAlarm = skillOf<Command.SnoozeAlarm>("snooze_alarm", reply = { c, _ -> words.snoozeReply(c) }) { c, _ ->
        if (clockApp.controlsAlarms) {
            Step.Launch(
                listOf(Intent(AlarmClock.ACTION_SNOOZE_ALARM).apply { c.minutes?.let { putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, it) } }),
                words.snoozed(),
            )
        } else {
            alarmsByHand(words.cantSnooze())
        }
    }

    // Only a ringing timer can be stopped from outside the clock app; otherwise its timers screen.
    val stopTimer = skillOf<Command.StopTimer>("stop_timer", reply = { _, _ -> words.stopTimerReply() }) { _, _ ->
        if (clockApp.stopsTimers) {
            Step.Launch(listOf(Intent(AlarmClock.ACTION_DISMISS_TIMER), Intent(AlarmClock.ACTION_SHOW_TIMERS)), words.timerStopped())
        } else {
            Step.Launch(listOf(Intent(AlarmClock.ACTION_SHOW_TIMERS), Intent(AlarmClock.ACTION_SHOW_ALARMS)), spoken = words.cantStopTimer())
        }
    }

    val setTimer = skillOf<Command.SetTimer>(
        "set_timer",
        matchers = listOf(ClockMatchers.timer),
        reply = { c, _ -> words.timerReply(c) },
    ) { c, _ ->
        Step.Launch(
            listOf(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, c.seconds)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .apply { c.label?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it.replaceFirstChar(Char::titlecase)) } },
            ),
            words.timerSet(c),
        )
    }

    val showTimers = skillOf<Command.ShowTimers>("show_timers", reply = { _, _ -> words.showTimersReply() }) { _, _ ->
        Step.Launch(listOf(Intent(AlarmClock.ACTION_SHOW_TIMERS), Intent(AlarmClock.ACTION_SHOW_ALARMS)))
    }

    val setAlarm = skillOf<Command.SetAlarm>(
        "set_alarm",
        matchers = listOf(ClockMatchers.alarm),
        reply = { c, _ -> words.alarmReply(c) },
    ) { c, _ ->
        Step.Launch(
            listOf(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, c.hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, c.minute)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .apply { c.label?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it.replaceFirstChar(Char::titlecase)) } }
                    .apply { if (c.days.isNotEmpty()) putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(c.days.map(::calendarDay))) },
            ),
            words.alarmSet(c),
        )
    }

    val showAlarms = skillOf<Command.ShowAlarms>("show_alarms", reply = { _, _ -> words.showAlarmsReply() }) { _, _ ->
        Step.Launch(listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS)))
    }

    /** In the order their matchers are asked: turning off before setting ("cancel my 7am alarm"). */
    val all: List<Skill<*>> = listOf(dismissAlarm, snoozeAlarm, stopTimer, setTimer, showTimers, setAlarm, showAlarms)

    /** The alarms, for the user to change, with [why] said: this clock app won't do it when asked. */
    private fun alarmsByHand(why: String): Step = Step.Launch(listOf(Intent(AlarmClock.ACTION_SHOW_ALARMS)), spoken = why)

    /** As `java.util.Calendar` numbers them: Sunday is 1, Monday 2. */
    private fun calendarDay(day: DayOfWeek): Int = day.value % 7 + 1

    /** The clock app's own "dismiss": it finds the alarm (or asks which one) and turns it off. */
    private fun dismiss(target: AlarmTarget): Step {
        val intent = Intent(AlarmClock.ACTION_DISMISS_ALARM)
        when (target) {
            AlarmTarget.Ringing -> Unit
            AlarmTarget.Next -> intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
            AlarmTarget.All -> intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_ALL)
            is AlarmTarget.At -> {
                intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                    .putExtra(AlarmClock.EXTRA_HOUR, target.hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, target.minute)
                target.pm?.let { intent.putExtra(AlarmClock.EXTRA_IS_PM, it) }
            }
            is AlarmTarget.Labeled -> intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_LABEL)
                .putExtra(AlarmClock.EXTRA_MESSAGE, target.label)
        }
        return Step.Launch(listOf(intent), words.dismissed(target))
    }
}
